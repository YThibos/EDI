package io.github.ythibos.edi.domain.validation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

public record ValidationStage(StageName name, StageState state, List<CommandEvidence> evidence, List<Finding> findings, boolean endToEnd) {

    public ValidationStage {
        Objects.requireNonNull(name, "A validation stage has its name.");
        Objects.requireNonNull(state, () -> name.word() + " has its state.");
        evidence = List.copyOf(evidence);
        findings = List.copyOf(findings);
    }

    public ValidationStage(StageName name, StageState state, List<CommandEvidence> evidence, List<Finding> findings) {
        this(name, state, evidence, findings, false);
    }

    public static ValidationStage verifying(List<CommandEvidence> planned, boolean endToEnd) {
        return new ValidationStage(StageName.VERIFY, StageState.RUNNING, planned, List.of(), endToEnd);
    }

    public static ValidationStage reviewing() {
        return new ValidationStage(StageName.REVIEW, StageState.RUNNING, List.of(), List.of());
    }

    public static ValidationStage keepingTheReviewedApproval() {
        return new ValidationStage(StageName.REVIEW, StageState.PASSED, List.of(), List.of());
    }

    public static ValidationStage syncedWithTheTarget() {
        return new ValidationStage(StageName.BASE_SYNC, StageState.PASSED, List.of(), List.of());
    }

    public static ValidationStage behindTheTarget(String targetRef, String targetCommit) {
        return new ValidationStage(StageName.BASE_SYNC, StageState.FAILED, List.of(), List.of(Finding.ofATargetAhead(targetRef, targetCommit)));
    }

    public static ValidationStage publishing() {
        return new ValidationStage(StageName.PUBLISH, StageState.RUNNING, List.of(), List.of());
    }

    public static ValidationStage readingTheChecks() {
        return new ValidationStage(StageName.CHECKS, StageState.RUNNING, List.of(), List.of());
    }

    public List<CommandEvidence> commandsToRun() {
        return evidence.stream().filter(command -> !command.isRecorded()).toList();
    }

    public ValidationStage withEvidence(CommandEvidence updated) {
        return new ValidationStage(name, state, evidence.stream().map(command -> sameCheck(command, updated) ? updated : command).toList(), findings,
                endToEnd);
    }

    public ValidationStage finished() {
        List<Finding> failures = evidence.stream().filter(command -> !command.passed()).map(Finding::ofAFailedCheck).toList();
        return concluded(failures.isEmpty() ? StageState.PASSED : StageState.FAILED, failures);
    }

    public ValidationStage reviewed(List<Finding> raised) {
        return concluded(raised.stream().anyMatch(Finding::callsForAction) ? StageState.FAILED : StageState.PASSED, raised);
    }

    public ValidationStage published() {
        return concluded(StageState.PASSED, List.of());
    }

    public ValidationStage readyForReview() {
        return concluded(StageState.PASSED, List.of());
    }

    public ValidationStage passedLeavingADraft(Finding why) {
        return concluded(StageState.PASSED, List.of(why));
    }

    public ValidationStage failedOnTheRequest(Finding finding) {
        return concluded(StageState.FAILED, List.of(finding));
    }

    public ValidationStage refused(String why) {
        return concluded(StageState.FAILED, List.of(Finding.ofARefusal(name, why)));
    }

    public ValidationStage couldNotRun(String why) {
        return concluded(StageState.FAILED, List.of(Finding.ofAStageThatCouldNotRun(name, why)));
    }

    public ValidationStage answered(List<Integer> numbers, FindingAnswer answer) {
        name.whyItTakesNoAnswer().ifPresent(why -> {
            throw new Refusal(Rule.VALIDATION_ANSWER, why);
        });
        if (isRunning()) {
            throw new Refusal(Rule.VALIDATION_ANSWER, name.word() + " still runs, so its findings are not raised yet.");
        }
        if (numbers.isEmpty()) {
            throw new Refusal(Rule.VALIDATION_ANSWER, "An answer names the findings it answers by their numbers.");
        }
        List<Finding> answered = new ArrayList<>(findings);
        numbers.stream().distinct().forEach(number -> answered.set(indexOf(number), findingNumbered(number).answeredWith(answer, number)));
        return concluded(state, answered);
    }

    public List<KeyedFinding> keyedFindingsOf(ValidationId validation) {
        return IntStream.rangeClosed(1, findings.size())
                .mapToObj(number -> new KeyedFinding(new FindingKey(validation, name, number), findings.get(number - 1)))
                .toList();
    }

    public boolean judgedTheChange() {
        return passed() || findings.stream().anyMatch(Finding::callsForAction);
    }

    public boolean awaitsItsEndToEndSession() {
        return isRunning() && endToEnd && evidence.stream().allMatch(CommandEvidence::passed);
    }

    public Optional<Instant> commandsEndedAt() {
        return evidence.stream().map(CommandEvidence::endedAt).flatMap(Optional::stream).max(Comparator.naturalOrder());
    }

    public boolean isRunning() {
        return state == StageState.RUNNING;
    }

    public boolean passed() {
        return state == StageState.PASSED;
    }

    private ValidationStage concluded(StageState reached, List<Finding> raised) {
        return new ValidationStage(name, reached, evidence, raised, endToEnd);
    }

    private Finding findingNumbered(int number) {
        if (number < 1 || number > findings.size()) {
            throw new Refusal(Rule.VALIDATION_ANSWER, name.word() + " raised no finding " + number + "; its findings are numbered 1 to "
                    + findings.size() + ".");
        }
        return findings.get(indexOf(number));
    }

    private static int indexOf(int number) {
        return number - 1;
    }

    private static boolean sameCheck(CommandEvidence command, CommandEvidence updated) {
        return command.command().check() == updated.command().check();
    }
}
