package io.github.ythibos.edi.domain.task;

import static io.github.ythibos.edi.domain.task.TaskStage.CHANGING;
import static io.github.ythibos.edi.domain.task.TaskStage.DELIVERED;
import static io.github.ythibos.edi.domain.task.TaskStage.DROPPED;
import static io.github.ythibos.edi.domain.task.TaskStage.LANDED;
import static io.github.ythibos.edi.domain.task.TaskStage.MERGED;
import static io.github.ythibos.edi.domain.task.TaskStage.QUEUED;
import static io.github.ythibos.edi.domain.task.TaskStage.READY;
import static io.github.ythibos.edi.domain.task.TaskStage.RETIRED;
import static io.github.ythibos.edi.domain.task.TaskStage.WORKING;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.landing.AfterTheMergedHead;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.StageTrigger.CaptainItemAnswered;
import io.github.ythibos.edi.domain.task.StageTrigger.Change;
import io.github.ythibos.edi.domain.task.StageTrigger.CleanUp;
import io.github.ythibos.edi.domain.task.StageTrigger.Dispatch;
import io.github.ythibos.edi.domain.task.StageTrigger.DoneReported;
import io.github.ythibos.edi.domain.task.StageTrigger.Drop;
import io.github.ythibos.edi.domain.task.StageTrigger.FinishedByThePrimary;
import io.github.ythibos.edi.domain.task.StageTrigger.ForgeObserved;
import io.github.ythibos.edi.domain.task.StageTrigger.LandingObserved;
import io.github.ythibos.edi.domain.task.StageTrigger.RequestMerged;
import io.github.ythibos.edi.domain.task.StageTrigger.TakenByThePrimary;

public record StageTransitions(TaskId task, TaskKind kind) {

    private static final Set<TaskStage> ONGOING = stagesThat(TaskStage::isOngoing);
    private static final Set<TaskStage> HANDED_OVER = stagesThat(TaskStage::isHandedOver);
    private static final Set<TaskStage> MERGEABLE = stagesThat(TaskStage::isMergeable);
    private static final Set<TaskStage> DROPPABLE = stagesThat(stage -> !stage.isClosed());
    private static final String REPORT_NOT_FILED = "its report.md is not filed";

    public StageChange move(TaskStage stage, StageTrigger trigger) {
        return switch (trigger) {
            case Dispatch dispatch -> dispatched(stage, dispatch);
            case TakenByThePrimary taken -> takenByThePrimary(stage, taken);
            case DoneReported done -> delivered(stage, done);
            case FinishedByThePrimary finished -> finishedByThePrimary(stage, finished);
            case ForgeObserved view -> observedOnTheForge(stage, view);
            case Change change -> changing(stage, change);
            case RequestMerged merge -> merged(stage, merge);
            case LandingObserved landing -> landed(stage, landing);
            case CleanUp cleanUp -> retired(stage, cleanUp);
            case CaptainItemAnswered answered -> closedByItsAnswer(stage, answered);
            case Drop drop -> dropped(stage, drop);
        };
    }

    public List<String> deliveryGapsOf(DoneReported done) {
        List<String> gaps = new ArrayList<>();
        done.uncommittedPaths().forEach(path -> gaps.add(path + " is not committed"));
        if (!done.snapshotVersions().isEmpty()) {
            gaps.add("push-bound work carries no -SNAPSHOT version, and the branch adds one at " + String.join(", ", done.snapshotVersions()));
        }
        if (!done.unacknowledgedMessages().isEmpty()) {
            gaps.add(unacknowledgedGapOf(done.unacknowledgedMessages()));
        }
        done.heldByItsRun().ifPresent(gaps::add);
        gaps.addAll(handOverGapsOf(done));
        return gaps;
    }

    public List<String> readinessGapsOf(ForgeObserved view) {
        List<String> gaps = new ArrayList<>();
        if (kind != TaskKind.SHIP) {
            gaps.add("only a ship's request is reviewed on the forge");
        }
        if (view.draft()) {
            gaps.add("its request is a draft");
        }
        view.heldByItsRun().ifPresent(gaps::add);
        if (view.checksFailing()) {
            gaps.add("its checks fail on its head");
        }
        if (!view.atTheDeliveredHead()) {
            gaps.add("its request's head is not the delivered head");
        }
        if (view.textRefused()) {
            gaps.add("the publish check refuses its request's text");
        }
        view.missingReleaseLabels().ifPresent(missing -> gaps.add("its request carries none of the labels " + missing));
        return gaps;
    }

    private static Set<TaskStage> stagesThat(Predicate<TaskStage> belongs) {
        return Arrays.stream(TaskStage.values()).filter(belongs).collect(Collectors.toCollection(() -> EnumSet.noneOf(TaskStage.class)));
    }

    private StageChange dispatched(TaskStage stage, Dispatch dispatch) {
        requireFrom(stage, EnumSet.of(QUEUED), WORKING);
        refuseAnyOf(stage, dispatchGapsOf(dispatch));
        return change(stage, WORKING, "dispatched");
    }

    private void requireFrom(TaskStage stage, Set<TaskStage> from, TaskStage to) {
        if (!from.contains(stage)) {
            throw new Refusal(Rule.TASK_STAGE, task + " is " + stage.word() + ", and a task becomes " + to.word() + " only from " + wordsOf(from) + ".");
        }
    }

    private static String wordsOf(Set<TaskStage> stages) {
        return listed(stages.stream().map(TaskStage::word).toList(), "or");
    }

    private static String listed(List<String> items, String conjunction) {
        if (items.size() == 1) {
            return items.getFirst();
        }
        return String.join(", ", items.subList(0, items.size() - 1)) + " " + conjunction + " " + items.getLast();
    }

    private void refuseAnyOf(TaskStage stage, List<String> gaps) {
        if (!gaps.isEmpty()) {
            throw new Refusal(Rule.TASK_STAGE, task + " stays " + stage.word() + ": " + String.join("; ", gaps) + ".");
        }
    }

    private List<String> dispatchGapsOf(Dispatch dispatch) {
        List<String> gaps = new ArrayList<>();
        if (kind == TaskKind.CAPTAIN) {
            gaps.add("a captain item gets no worker");
        }
        gaps.addAll(dispatch.holds().reasons());
        if (!dispatch.unmetWaits().isEmpty()) {
            gaps.add("it waits for " + listed(dispatch.unmetWaits().stream().map(TaskId::toString).toList(), "and"));
        }
        if (!dispatch.capacityFree()) {
            gaps.add("its project or plan has no room for another worker");
        }
        return gaps;
    }

    private StageChange takenByThePrimary(TaskStage stage, TakenByThePrimary taken) {
        requireFrom(stage, EnumSet.of(QUEUED), WORKING);
        refuseAnyOf(stage, takeGapsOf(taken));
        return change(stage, WORKING, "the primary took it to do itself on the captain's word");
    }

    private List<String> takeGapsOf(TakenByThePrimary taken) {
        List<String> gaps = new ArrayList<>();
        if (kind != TaskKind.SHIP) {
            gaps.add("the primary does only a ship itself");
        }
        gaps.addAll(taken.holds().reasons());
        if (!taken.unmetWaits().isEmpty()) {
            gaps.add("it waits for " + listed(taken.unmetWaits().stream().map(TaskId::toString).toList(), "and"));
        }
        if (taken.deliversADraftForReview()) {
            gaps.add("it delivers a draft for review, which only a passed validation opens, and only a worker runs edi validate");
        }
        return gaps;
    }

    private StageChange change(TaskStage from, TaskStage to, String reason) {
        return new StageChange(task, from, to, reason, List.of());
    }

    private StageChange delivered(TaskStage stage, DoneReported done) {
        requireFrom(stage, ONGOING, DELIVERED);
        refuseAnyOf(stage, deliveryGapsOf(done));
        return change(stage, DELIVERED, "its worker reported done");
    }

    private StageChange finishedByThePrimary(TaskStage stage, FinishedByThePrimary finished) {
        requireFrom(stage, ONGOING, DELIVERED);
        refuseAnyOf(stage, deliveryGapsOf(finished.done()));
        return change(stage, DELIVERED, "the primary finished it itself");
    }

    private static String unacknowledgedGapOf(List<Integer> messages) {
        String numbers = listed(messages.stream().map(String::valueOf).toList(), "and");
        return messages.size() == 1 ? "message " + numbers + " waits unacknowledged" : "messages " + numbers + " wait unacknowledged";
    }

    private List<String> handOverGapsOf(DoneReported done) {
        return switch (kind) {
            case SHIP -> done.handOverGaps();
            case SCOUT -> done.reportFiled() ? List.of() : List.of(REPORT_NOT_FILED);
            case CAPTAIN -> List.of();
        };
    }

    private StageChange observedOnTheForge(TaskStage stage, ForgeObserved view) {
        return stage == READY ? noLongerReady(view) : readied(stage, view);
    }

    private StageChange noLongerReady(ForgeObserved view) {
        List<String> gaps = readinessGapsOf(view);
        if (gaps.isEmpty()) {
            throw new Refusal(Rule.TASK_STAGE, task + " stays ready: its request is still ready for review.");
        }
        return change(READY, DELIVERED, "its request is no longer ready: " + String.join("; ", gaps));
    }

    private StageChange readied(TaskStage stage, ForgeObserved view) {
        requireFrom(stage, EnumSet.of(DELIVERED), READY);
        refuseAnyOf(stage, readinessGapsOf(view));
        return change(stage, READY, "its request is ready for review");
    }

    private StageChange changing(TaskStage stage, Change change) {
        requireFrom(stage, HANDED_OVER, CHANGING);
        return change(stage, CHANGING, change.cause().sentence());
    }

    private StageChange merged(TaskStage stage, RequestMerged merge) {
        requireFrom(stage, MERGEABLE, MERGED);
        return new StageChange(task, stage, MERGED, mergedReasonOf(merge), merge.after().notLanded());
    }

    private static String mergedReasonOf(RequestMerged merge) {
        String mergedAt = "merged at " + merge.mergedHead();
        AfterTheMergedHead after = merge.after();
        if (!after.notLanded().isEmpty()) {
            return mergedAt + "; " + notLandedOf(after.notLanded());
        }
        return after.heldByTheBase() == 0 ? mergedAt : mergedAt + "; " + heldByTheBaseOf(after.heldByTheBase());
    }

    private static String notLandedOf(List<BranchCommit> commits) {
        return countOf(commits.size()) + " not landed: " + String.join(", ", commits.stream().map(BranchCommit::shortId).toList());
    }

    private static String heldByTheBaseOf(int commits) {
        return "the " + countOf(commits) + " after it " + (commits == 1 ? "holds" : "hold") + " nothing the base lacks, so no decision is raised";
    }

    private static String countOf(int commits) {
        return commits == 1 ? "1 commit" : commits + " commits";
    }

    private StageChange landed(TaskStage stage, LandingObserved landing) {
        requireFrom(stage, EnumSet.of(MERGED), LANDED);
        refuseAnyOf(stage, landingGapsOf(landing));
        return change(stage, LANDED, "every commit up to the merged head is in the base");
    }

    private static List<String> landingGapsOf(LandingObserved landing) {
        List<String> gaps = new ArrayList<>();
        if (!landing.landedCommitInTheBase()) {
            gaps.add("the commit the merge landed is not in the base yet");
        }
        if (!landing.commitsAfterTheMergedHead().isEmpty()) {
            gaps.add(notLandedOf(landing.commitsAfterTheMergedHead()));
        }
        return gaps;
    }

    private StageChange retired(TaskStage stage, CleanUp cleanUp) {
        requireFrom(stage, EnumSet.of(cleanedUpFrom()), RETIRED);
        refuseAnyOf(stage, cleanUpGapsOf(cleanUp));
        return change(stage, RETIRED, cleanUp.reason());
    }

    private TaskStage cleanedUpFrom() {
        return kind == TaskKind.SCOUT ? DELIVERED : LANDED;
    }

    private List<String> cleanUpGapsOf(CleanUp cleanUp) {
        List<String> gaps = new ArrayList<>();
        cleanUp.leftovers().stream().sorted().forEach(leftover -> gaps.add(leftover.phrase() + " is not retired"));
        if (kind == TaskKind.SCOUT && !cleanUp.reportFiled()) {
            gaps.add(REPORT_NOT_FILED);
        }
        return gaps;
    }

    private StageChange closedByItsAnswer(TaskStage stage, CaptainItemAnswered answered) {
        requireFrom(stage, EnumSet.of(QUEUED), RETIRED);
        refuseAnyOf(stage, answerGapsOf(answered));
        return change(stage, RETIRED, "its decision is answered");
    }

    private List<String> answerGapsOf(CaptainItemAnswered answered) {
        List<String> gaps = new ArrayList<>();
        if (kind != TaskKind.CAPTAIN) {
            gaps.add("only a captain item is closed by the answer to its decision");
        }
        gaps.addAll(answered.holdsAfterTheAnswer().reasons());
        return gaps;
    }

    private StageChange dropped(TaskStage stage, Drop drop) {
        requireFrom(stage, DROPPABLE, DROPPED);
        refuseAnyOf(stage, dropGapsOf(drop));
        return change(stage, DROPPED, "dropped on the captain's word");
    }

    private static List<String> dropGapsOf(Drop drop) {
        if (drop.unlandedWork().isEmpty() || drop.discardingWork()) {
            return List.of();
        }
        return List.of(String.join("; ", drop.unlandedWork()) + ", and the captain's word does not discard it");
    }
}
