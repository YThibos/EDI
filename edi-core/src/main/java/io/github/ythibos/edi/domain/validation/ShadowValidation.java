package io.github.ythibos.edi.domain.validation;

import java.util.Objects;

import io.github.ythibos.edi.domain.task.TaskId;

public record ShadowValidation(ValidationId id, TaskId task, String head, ValidationOutcome outcome) {

    private static final String ABANDONED = "abandoned";

    public ShadowValidation {
        Objects.requireNonNull(id, "A shadow validation has its number.");
        Objects.requireNonNull(task, () -> id + " validated a task.");
        Objects.requireNonNull(head, () -> id + " validated a head commit.");
        Objects.requireNonNull(outcome, () -> id + " has an outcome.");
    }

    public String outcomeInWords() {
        return outcome.isUnderWay() ? ABANDONED : outcome.words();
    }
}
