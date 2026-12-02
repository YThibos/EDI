package io.github.ythibos.edi.domain.validation;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;

public record Validation(
        ValidationId id,
        TaskId task,
        String head,
        BaseBranch target,
        String baseCommit,
        PipelineIntent intent,
        ValidationRole role,
        List<ValidationStage> stages,
        ValidationOutcome outcome,
        Instant started) {

    public Validation {
        Objects.requireNonNull(id, "A validation has its number.");
        Objects.requireNonNull(task, () -> id + " validates a task.");
        requireACommit(head, id + " validates a head commit.");
        Objects.requireNonNull(target, () -> id + " names the branch its request targets.");
        requireACommit(baseCommit, id + " names the base commit its head is compared with.");
        Objects.requireNonNull(intent, () -> id + " is judged against the captain's intent.");
        Objects.requireNonNull(role, () -> id + " is of record or in shadow.");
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

    public Validation startingItsStage(ValidationStage stage) {
        return new Validation(id, task, head, target, baseCommit, intent, role, Stream.concat(stages.stream(), Stream.of(stage)).toList(), outcome, started);
    }

    public Validation withStage(ValidationStage changed) {
        return new Validation(id, task, head, target, baseCommit, intent, role,
                stages.stream().map(stage -> stage.name() == changed.name() ? changed : stage).toList(), outcome, started);
    }

    public Validation settledOnceEveryStageFinished() {
        if (stages.stream().anyMatch(ValidationStage::isRunning)) {
            return this;
        }
        return withOutcome(stages.stream().allMatch(ValidationStage::passed) ? ValidationOutcome.PASSED : ValidationOutcome.FAILED);
    }

    public Validation superseded() {
        return withOutcome(ValidationOutcome.SUPERSEDED);
    }

    public boolean isRunning() {
        return outcome == ValidationOutcome.RUNNING;
    }

    public boolean passed() {
        return outcome == ValidationOutcome.PASSED;
    }

    public boolean isOfRecord() {
        return role == ValidationRole.RECORD;
    }

    public boolean validates(String commit) {
        return head.equals(commit);
    }

    public String outgoing() {
        return baseCommit + ".." + head;
    }

    private Validation withOutcome(ValidationOutcome concluded) {
        return new Validation(id, task, head, target, baseCommit, intent, role, stages, concluded, started);
    }

    private static void requireACommit(String commit, String message) {
        if (commit == null || commit.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }
}
