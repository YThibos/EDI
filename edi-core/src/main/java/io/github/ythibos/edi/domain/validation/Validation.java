package io.github.ythibos.edi.domain.validation;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;

public record Validation(
        ValidationId id,
        TaskId task,
        String head,
        BaseBranch target,
        String baseCommit,
        PipelineIntent intent,
        boolean publishes,
        int round,
        ReviewScope scope,
        List<ValidationStage> stages,
        ValidationOutcome outcome,
        Instant started) implements RunOfRecord {

    public static final int FIRST_ROUND = 1;

    public Validation {
        Objects.requireNonNull(id, "A validation has its number.");
        Objects.requireNonNull(task, () -> id + " validates a task.");
        requireACommit(head, id + " validates a head commit.");
        Objects.requireNonNull(target, () -> id + " names the branch its request targets.");
        requireACommit(baseCommit, id + " names the base commit its head is compared with.");
        Objects.requireNonNull(intent, () -> id + " is judged against the captain's intent.");
        if (round < FIRST_ROUND) {
            throw new IllegalArgumentException("The review rounds of " + task + " are numbered from 1: " + round);
        }
        Objects.requireNonNull(scope, () -> id + " says what its review reads.");
        stages = List.copyOf(stages);
        Objects.requireNonNull(outcome, () -> id + " has an outcome.");
        Objects.requireNonNull(started, () -> id + " records when it started.");
    }

    public Optional<ValidationStage> stage(StageName name) {
        return stages.stream().filter(stage -> stage.name() == name).findFirst();
    }

    public ValidationStage verify() {
        return stage(StageName.VERIFY).orElseThrow(() -> new IllegalStateException(id + " has no Verify stage."));
    }

    public ValidationStage review() {
        return stage(StageName.REVIEW).orElseThrow(() -> new IllegalStateException(id + " has no Review stage."));
    }

    public ValidationStage judgedBy(ReviewerKind reviewer) {
        return reviewer.runsTheChange() ? verify() : review();
    }

    public ValidationStage publish() {
        return stage(StageName.PUBLISH).orElseThrow(() -> new IllegalStateException(id + " has no Publish stage."));
    }

    public ValidationStage checks() {
        return stage(StageName.CHECKS).orElseThrow(() -> new IllegalStateException(id + " has no Checks stage."));
    }

    public Validation startingItsStage(ValidationStage stage) {
        return new Validation(id, task, head, target, baseCommit, intent, publishes, round, scope,
                Stream.concat(stages.stream(), Stream.of(stage)).toList(), outcome, started);
    }

    public Validation withStage(ValidationStage changed) {
        return new Validation(id, task, head, target, baseCommit, intent, publishes, round, scope,
                stages.stream().map(stage -> stage.name() == changed.name() ? changed : stage).toList(), outcome, started);
    }

    public Validation afterAStageFinished() {
        if (stages.stream().anyMatch(ValidationStage::isRunning)) {
            return this;
        }
        if (awaitsItsPublication()) {
            return startingItsStage(ValidationStage.publishing());
        }
        if (awaitsItsChecks()) {
            return startingItsStage(ValidationStage.readingTheChecks());
        }
        return withOutcome(stages.stream().allMatch(ValidationStage::passed) ? ValidationOutcome.PASSED : ValidationOutcome.FAILED);
    }

    public boolean isPublishing() {
        return isRunning() && stage(StageName.PUBLISH).filter(ValidationStage::isRunning).isPresent();
    }

    public boolean isReadingItsChecks() {
        return isRunning() && stage(StageName.CHECKS).filter(ValidationStage::isRunning).isPresent();
    }

    public boolean readsItsPinnedHead() {
        return isRunning() && stages.stream().anyMatch(stage -> stage.isRunning() && stage.name().readsThePinnedHead());
    }

    public Validation answered(StageName name, List<Integer> numbers, FindingAnswer answer) {
        ValidationStage stage = stage(name).orElseThrow(() -> new Refusal(Rule.VALIDATION_ANSWER, id + " has no " + name.word() + " stage."));
        return withStage(stage.answered(numbers, answer));
    }

    public List<KeyedFinding> keyedFindings() {
        return stages.stream().flatMap(stage -> stage.keyedFindingsOf(id).stream()).toList();
    }

    public List<KeyedFinding> findingsAwaitingTheirFix() {
        return keyedFindings().stream()
                .filter(keyed -> keyed.key().stage().isAnsweredByTheWorker() && keyed.finding().awaitsItsFix())
                .toList();
    }

    public boolean judgedItsHead() {
        return stage(StageName.REVIEW).filter(ValidationStage::judgedTheChange).isPresent();
    }

    public boolean isInItsReview() {
        return stage(StageName.REVIEW).filter(ValidationStage::isRunning).isPresent();
    }

    public boolean couldNotBeReviewed() {
        return stage(StageName.REVIEW).filter(review -> !review.isRunning() && !review.judgedTheChange()).isPresent();
    }

    public boolean hasOnlyTheStageOf(ReviewerKind reviewer) {
        return stages.stream().filter(ValidationStage::isRunning).map(ValidationStage::name).allMatch(reviewer.stage()::equals);
    }

    public int nextRound() {
        return round + 1;
    }

    public Validation superseded() {
        return withOutcome(ValidationOutcome.SUPERSEDED);
    }

    @Override
    public boolean isRunning() {
        return outcome == ValidationOutcome.RUNNING;
    }

    @Override
    public boolean isUnderWay() {
        return outcome.isUnderWay();
    }

    @Override
    public boolean stillChanges(Delivery request) {
        return !passedAt(request.headCommit());
    }

    @Override
    public String whatStillChanges(Delivery request) {
        return "its validation " + whereItStands() + (passed() ? ", not at its request's head" : "");
    }

    @Override
    public Optional<String> whatHoldsTheDone() {
        return isRunning() ? Optional.of("its validation is still running") : Optional.empty();
    }

    @Override
    public Optional<String> stepAtWork() {
        return isRunning() ? Optional.of(namesOfTheStagesThat(ValidationStage::isRunning)) : Optional.empty();
    }

    @Override
    public Optional<String> activityInTheSitrep() {
        return stepAtWork().map(stages -> "validation " + stages);
    }

    @Override
    public String headingInTheHandover() {
        return "The validation";
    }

    @Override
    public String inTheHandover() {
        return "The latest validation, " + id.value() + ", " + whereItStands() + ".";
    }

    @Override
    public String inTheTaskDetail() {
        return "Validation " + id.value() + " " + whereItStands();
    }

    @Override
    public String inTheWorkerDetail() {
        return inTheTaskDetail() + ".";
    }

    public boolean passed() {
        return outcome == ValidationOutcome.PASSED;
    }

    public boolean passedAt(String commit) {
        return passed() && validates(commit);
    }

    public boolean settledShortOfAPass() {
        return !isRunning() && !passed();
    }

    public boolean validates(String commit) {
        return head.equals(commit);
    }

    public String outgoing() {
        return baseCommit + ".." + head;
    }

    private boolean awaitsItsPublication() {
        return publishes && stage(StageName.PUBLISH).isEmpty() && stages.stream().allMatch(ValidationStage::passed);
    }

    private boolean awaitsItsChecks() {
        return publishes && stage(StageName.CHECKS).isEmpty() && stages.stream().allMatch(ValidationStage::passed);
    }

    private Validation withOutcome(ValidationOutcome concluded) {
        return new Validation(id, task, head, target, baseCommit, intent, publishes, round, scope, stages, concluded, started);
    }

    private String whereItStands() {
        return switch (outcome) {
            case RUNNING -> "is still at work in " + stagesThat(ValidationStage::isRunning);
            case PASSED -> "passed at " + head;
            case FAILED -> "failed in " + stagesThat(stage -> !stage.passed());
            case AWAITING_THE_WORKER, AWAITING_THE_CAPTAIN -> "is " + outcome.words() + " after " + stagesThat(stage -> !stage.passed());
            case SUPERSEDED -> "was superseded";
        };
    }

    private String stagesThat(Predicate<ValidationStage> hold) {
        long held = stages.stream().filter(hold).count();
        return "its " + namesOfTheStagesThat(hold) + (held == 1 ? " stage" : " stages");
    }

    private String namesOfTheStagesThat(Predicate<ValidationStage> hold) {
        return stages.stream().filter(hold).map(stage -> stage.name().word()).collect(Collectors.joining(" and "));
    }

    private static void requireACommit(String commit, String message) {
        if (commit == null || commit.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }
}
