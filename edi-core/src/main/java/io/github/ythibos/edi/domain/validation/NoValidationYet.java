package io.github.ythibos.edi.domain.validation;

import java.util.Objects;
import java.util.Optional;

import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.RunOfRecord;
import io.github.ythibos.edi.domain.task.TaskId;

public record NoValidationYet(TaskId task) implements RunOfRecord {

    public NoValidationYet {
        Objects.requireNonNull(task, "No validation yet is said of a task.");
    }

    @Override
    public boolean isRunning() {
        return false;
    }

    @Override
    public boolean isUnderWay() {
        return false;
    }

    @Override
    public boolean stillChanges(Delivery request) {
        return true;
    }

    @Override
    public String whatStillChanges(Delivery request) {
        return "no validation of its head has passed yet";
    }

    @Override
    public Optional<String> whatHoldsTheDone() {
        return Optional.of("no validation of record has passed yet: run `edi validate`");
    }

    @Override
    public Optional<String> stepAtWork() {
        return Optional.empty();
    }

    @Override
    public Optional<String> activityInTheSitrep() {
        return Optional.empty();
    }

    @Override
    public String headingInTheHandover() {
        return "The validation";
    }

    @Override
    public String inTheHandover() {
        return "No validation of the task has run yet.";
    }

    @Override
    public String inTheTaskDetail() {
        return "No validation has run yet";
    }

    @Override
    public String inTheWorkerDetail() {
        return inTheTaskDetail() + ".";
    }
}
