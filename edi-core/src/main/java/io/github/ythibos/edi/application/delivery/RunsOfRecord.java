package io.github.ythibos.edi.application.delivery;

import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.domain.delivery.RunOfRecord;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.NoValidationYet;
import io.github.ythibos.edi.domain.validation.Validation;

@Component
public class RunsOfRecord {

    private final TaskStore tasks;
    private final ProjectRegistry registry;
    private final ValidationStore validations;

    public RunsOfRecord(TaskStore tasks, ProjectRegistry registry, ValidationStore validations) {
        this.tasks = tasks;
        this.registry = registry;
        this.validations = validations;
    }

    public Optional<RunOfRecord> latestOf(TaskId id) {
        Task task = tasks.get(id);
        return latestValidationOfRecord(task).or(() -> noValidationYetOf(task));
    }

    public boolean isRunningFor(TaskId task) {
        return latestOf(task).filter(RunOfRecord::isRunning).isPresent();
    }

    public boolean isUnderWayFor(TaskId task) {
        return latestOf(task).filter(RunOfRecord::isUnderWay).isPresent();
    }

    private Optional<RunOfRecord> latestValidationOfRecord(Task task) {
        return validations.of(task.id()).stream()
                .filter(Validation::isOfRecord)
                .reduce((_, later) -> later)
                .map(RunOfRecord.class::cast);
    }

    private Optional<RunOfRecord> noValidationYetOf(Task task) {
        return registeredProjectOf(task)
                .filter(project -> project.validatesItsDraftsForReview(task.intake()))
                .map(_ -> new NoValidationYet(task.id()));
    }

    private Optional<ProjectEntry> registeredProjectOf(Task task) {
        return task.intake().projects().stream().findFirst()
                .flatMap(name -> registry.entries().stream().filter(entry -> entry.project().name().equals(name)).findFirst());
    }
}
