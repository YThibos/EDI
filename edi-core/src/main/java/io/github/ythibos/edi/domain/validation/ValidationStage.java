package io.github.ythibos.edi.domain.validation;

import java.util.List;
import java.util.Objects;

public record ValidationStage(StageName name, StageState state, List<CommandEvidence> evidence, List<Finding> findings) {

    public ValidationStage {
        Objects.requireNonNull(name, "A validation stage has its name.");
        Objects.requireNonNull(state, () -> name.word() + " has its state.");
        evidence = List.copyOf(evidence);
        findings = List.copyOf(findings);
    }

    public static ValidationStage verifying(List<CommandEvidence> planned) {
        return new ValidationStage(StageName.VERIFY, StageState.RUNNING, planned, List.of());
    }

    public static ValidationStage reviewing() {
        return new ValidationStage(StageName.REVIEW, StageState.RUNNING, List.of(), List.of());
    }

    public List<CommandEvidence> commandsToRun() {
        return evidence.stream().filter(command -> !command.isRecorded()).toList();
    }

    public ValidationStage withEvidence(CommandEvidence updated) {
        return new ValidationStage(name, state, evidence.stream().map(command -> sameCheck(command, updated) ? updated : command).toList(), findings);
    }

    public ValidationStage finished() {
        List<Finding> failures = evidence.stream().filter(command -> !command.passed()).map(Finding::ofAFailedCheck).toList();
        return new ValidationStage(name, failures.isEmpty() ? StageState.PASSED : StageState.FAILED, evidence, failures);
    }

    public ValidationStage reviewed(List<Finding> raised) {
        return new ValidationStage(name, raised.stream().anyMatch(Finding::callsForAction) ? StageState.FAILED : StageState.PASSED, evidence, raised);
    }

    public ValidationStage couldNotRun(String why) {
        return new ValidationStage(name, StageState.FAILED, evidence, List.of(Finding.ofAStageThatCouldNotRun(name, why)));
    }

    public boolean isRunning() {
        return state == StageState.RUNNING;
    }

    public boolean passed() {
        return state == StageState.PASSED;
    }

    private static boolean sameCheck(CommandEvidence command, CommandEvidence updated) {
        return command.command().check() == updated.command().check();
    }
}
