package io.github.ythibos.edi.application.delivery;

import static java.util.function.Predicate.not;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.publish.PublishCheck;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.delivery.SnapshotVersions;
import io.github.ythibos.edi.domain.delivery.StepGap;
import io.github.ythibos.edi.domain.delivery.StepTextRules;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.DeliveryRefused;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.publish.AddedLine;
import io.github.ythibos.edi.domain.publish.TextVerdict;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.StageTrigger.DoneReported;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.validation.RunOfRecord;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public class DoneClaims {

    private final WorkerContext context;
    private final Git git;
    private final WorkersCopies copies;
    private final InboxStore inbox;
    private final DeliveryRecords records;
    private final LandedWorkCheck landedWork;
    private final Forges forges;
    private final PublishCheck publishCheck;
    private final ObservePipelines pipelines;
    private final RunsOfRecord runsOfRecord;
    private final DeliveryNotesQuery notes;
    private final StepsAfterLanding steps;
    private final DecisionStore decisions;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public DoneClaims(WorkerContext context, Git git, WorkersCopies copies, InboxStore inbox, DeliveryRecords records, LandedWorkCheck landedWork, Forges forges,
            PublishCheck publishCheck, ObservePipelines pipelines, RunsOfRecord runsOfRecord, DeliveryNotesQuery notes, StepsAfterLanding steps,
            DecisionStore decisions, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.context = context;
        this.git = git;
        this.copies = copies;
        this.inbox = inbox;
        this.records = records;
        this.landedWork = landedWork;
        this.forges = forges;
        this.publishCheck = publishCheck;
        this.pipelines = pipelines;
        this.runsOfRecord = runsOfRecord;
        this.notes = notes;
        this.steps = steps;
        this.decisions = decisions;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public ClaimedDone verify(WorkerId worker) {
        Workplace workplace = transaction.execute(_ -> context.of(worker.task()));
        ClaimedDone claimed = claimedIn(workplace);
        refuseAnyGapOf(worker, workplace, claimed.done());
        return claimed;
    }

    public ClaimedDone claimsOf(WorkerId worker) {
        return claimsOn(worker.task());
    }

    public ClaimedDone claimsOn(TaskId task) {
        return claimedIn(transaction.execute(_ -> context.of(task)));
    }

    private ClaimedDone claimedIn(Workplace workplace) {
        return switch (workplace.kind()) {
            case SHIP -> claimedByTheShip(workplace);
            case SCOUT -> new ClaimedDone(doneReportedIn(workplace, List.of(), List.of()), Optional.empty());
            case CAPTAIN -> new ClaimedDone(new DoneReported(List.of(), List.of(), List.of(), Optional.empty(), List.of(), false), Optional.empty());
        };
    }

    private ClaimedDone claimedByTheShip(Workplace workplace) {
        requireTheCopy(workplace);
        Optional<MergeRequestView> request = requestOf(workplace);
        return new ClaimedDone(doneReportedIn(workplace, snapshotVersionsIn(workplace), handOverGapsOf(workplace, request)), request);
    }

    private static void requireTheCopy(Workplace workplace) {
        if (!Files.isDirectory(workplace.worktree())) {
            throw new Refusal(Rule.DONE_CLAIMS, "The isolated copy " + workplace.worktree() + " is gone, so what the done claims cannot be checked.");
        }
    }

    private Optional<MergeRequestView> requestOf(Workplace workplace) {
        return workplace.followsARequest() ? records.requestFrom(workplace) : Optional.empty();
    }

    private List<String> snapshotVersionsIn(Workplace workplace) {
        Path clone = workplace.project().projectClone();
        String head = copies.headOf(workplace.copy());
        List<AddedLine> snapshots = SnapshotVersions.addedIn(git.buildFileLinesAddedSince(clone, workplace.baseRef(), head));
        List<AddedLine> refused = snapshots.isEmpty() ? snapshots : SnapshotVersions.outsideTheReactor(snapshots, git.reactorAt(clone, head));
        return SnapshotVersions.locationsOf(refused);
    }

    private List<String> handOverGapsOf(Workplace workplace, Optional<MergeRequestView> request) {
        DeliveryNote note = notes.noteOf(workplace.task().id());
        return Stream.concat(deliveryGapsOf(workplace, request, note).stream(), additionGapsOf(workplace, note).stream()).toList();
    }

    private List<String> deliveryGapsOf(Workplace workplace, Optional<MergeRequestView> request, DeliveryNote note) {
        return switch (workplace.delivery()) {
            case DRAFT_REVIEW -> Stream.concat(requestGapsOf(workplace, request).stream(), noteGapsOf(workplace, note).stream()).toList();
            case LOCAL_BRANCH, LOCAL_APPLY -> List.of();
            case REPORT -> reportGapsOf(workplace);
        };
    }

    private List<String> noteGapsOf(Workplace workplace, DeliveryNote note) {
        if (!note.hasTheSectionAfterLanding()) {
            return List.of("the delivery note " + workplace.report() + " has no `## " + DeliveryNote.AFTER_THE_MERGE_HEADING
                    + "` section holding one numbered step per line, or the single line `" + DeliveryNote.NO_STEPS_LINE + "`");
        }
        return Stream.concat(note.linesOutsideTheStepsFormat().stream().map(line -> linesGapOf(workplace, line)), stepGapsOf(workplace, note).stream())
                .toList();
    }

    private static String linesGapOf(Workplace workplace, String line) {
        return "the `## " + DeliveryNote.AFTER_THE_MERGE_HEADING + "` section of the delivery note " + workplace.report() + " holds the line `" + line
                + "`, which is neither a numbered step nor the single line `" + DeliveryNote.NO_STEPS_LINE + "`";
    }

    private List<String> stepGapsOf(Workplace workplace, DeliveryNote note) {
        return StepTextRules.gapsIn(note, steps.openBeside(workplace.task().id())).stream().map(StepGap::inWords).toList();
    }

    private List<String> requestGapsOf(Workplace workplace, Optional<MergeRequestView> request) {
        if (workplace.project().forge() == null) {
            return List.of(workplace.project().project().name() + " registers no forge, so no merge request can carry this work");
        }
        return request.map(found -> gapsOfTheRequest(workplace, found))
                .orElseGet(() -> List.of(records.noRequestFrom(workplace) + "; " + whoOpensTheRequestOf(workplace)));
    }

    private static String whoOpensTheRequestOf(Workplace workplace) {
        return workplace.project().validation().isEdisOfRecord()
                ? "`edi validate` opens it as a draft once its validation passes"
                : "the pipeline opens it as a draft, and edi deliver opens it when the pipeline cannot";
    }

    private List<String> gapsOfTheRequest(Workplace workplace, MergeRequestView request) {
        List<String> gaps = new ArrayList<>(request.gapsAsTheHandOverOf(workplace.dispatch().branch(), workplace.base(), copies.headOf(workplace.copy())));
        textGapOf(workplace, request).ifPresent(gaps::add);
        return gaps;
    }

    private Optional<String> textGapOf(Workplace workplace, MergeRequestView request) {
        RegisteredForge forge = workplace.project().requireForge();
        TextVerdict verdict = publishCheck.checkText(workplace.project().projectClone(), forges.serving(forge).textOf(forge, request.address()));
        return verdict.allowsPosting() ? Optional.empty() : Optional.of(verdict.asAGapOf(request.address().toString()));
    }

    private List<String> reportGapsOf(Workplace workplace) {
        List<String> gaps = new ArrayList<>();
        if (!isFiled(workplace.report())) {
            gaps.add("the report " + workplace.report() + " does not exist, and it is all a report delivery delivers");
        }
        List<String> changes = landedWork.of(workplace).findings();
        if (!changes.isEmpty()) {
            gaps.add("a report delivery carries no change, yet " + String.join(" and ", changes));
        }
        return gaps;
    }

    private static boolean isFiled(Path report) {
        return Files.isRegularFile(report);
    }

    private List<String> additionGapsOf(Workplace workplace, DeliveryNote note) {
        return note.additions().gapsIn(workplace.report().toString(), answeredDecisionsOf(workplace.task().id()));
    }

    private List<DecisionNumber> answeredDecisionsOf(TaskId task) {
        return transaction.execute(_ -> decisions.everyOneOfTask(task)).stream().filter(not(Decision::isOpen)).map(Decision::number).toList();
    }

    private DoneReported doneReportedIn(Workplace workplace, List<String> snapshotVersions, List<String> handOverGaps) {
        return new DoneReported(uncommittedPathsIn(workplace), snapshotVersions, messagesWaitingFor(workplace), heldByItsRun(workplace), handOverGaps,
                isFiled(workplace.report()));
    }

    private List<String> uncommittedPathsIn(Workplace workplace) {
        WorkersCopy copy = workplace.copy();
        return copies.isThere(copy) ? copies.uncommittedWorkIn(copy, copies.headOf(copy)).paths() : List.of();
    }

    private List<Integer> messagesWaitingFor(Workplace workplace) {
        return transaction.execute(_ -> inbox.unacknowledgedOf(workplace.task().id())).stream().map(InboxMessage::number).toList();
    }

    private Optional<String> heldByItsRun(Workplace workplace) {
        pipelines.observeAfresh(workplace);
        return transaction.execute(_ -> runsOfRecord.latestOf(workplace.task().id())).flatMap(RunOfRecord::whatHoldsTheDone);
    }

    private void refuseAnyGapOf(WorkerId worker, Workplace workplace, DoneReported done) {
        List<String> gaps = workplace.task().transitions().deliveryGapsOf(done);
        if (gaps.isEmpty()) {
            return;
        }
        transaction.executeWithoutResult(_ -> events.record(new DeliveryRefused(worker.task(), worker, gaps), Actor.CORE, clock.now()));
        throw new Refusal(Rule.DONE_CLAIMS, "This done is accepted once its claims hold: " + String.join("; ", gaps) + "." + inboxStepsFor(done)
                + reportStepsFor(workplace, done));
    }

    private static String inboxStepsFor(DoneReported done) {
        List<Integer> waiting = done.unacknowledgedMessages();
        if (waiting.isEmpty()) {
            return "";
        }
        if (waiting.size() == 1) {
            return " Read message " + waiting.getFirst() + " with edi inbox, act on it and acknowledge it with edi inbox ack " + waiting.getFirst() + ".";
        }
        return " Read the messages with edi inbox, act on each and acknowledge each with edi inbox ack <n>.";
    }

    private static String reportStepsFor(Workplace workplace, DoneReported done) {
        return workplace.kind() == TaskKind.SCOUT && !done.reportFiled() ? " A scout delivers its findings in " + workplace.report() + "." : "";
    }

    public record ClaimedDone(DoneReported done, Optional<MergeRequestView> request) {
    }
}
