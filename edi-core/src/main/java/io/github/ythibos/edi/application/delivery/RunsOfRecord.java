package io.github.ythibos.edi.application.delivery;

import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.PipelineRunStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.domain.delivery.RunOfRecord;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.Validation;

@Component
public class RunsOfRecord {

    private final TaskStore tasks;
    private final ProjectRegistry registry;
    private final PipelineRunStore runs;
    private final ValidationStore validations;

    public RunsOfRecord(TaskStore tasks, ProjectRegistry registry, PipelineRunStore runs, ValidationStore validations) {
        this.tasks = tasks;
        this.registry = registry;
        this.runs = runs;
        this.validations = validations;
    }

    public Optional<RunOfRecord> latestOf(TaskId task) {
        if (isValidatedByEdi(tasks.get(task).intake().projects().getFirst())) {
            return latestValidationOfRecord(task);
        }
        return runs.latestOf(task).map(RunOfRecord.class::cast);
    }

    public boolean isRunningFor(TaskId task) {
        return latestOf(task).filter(RunOfRecord::isRunning).isPresent();
    }

    private boolean isValidatedByEdi(ProjectName project) {
        return registry.entries().stream()
                .filter(entry -> entry.project().name().equals(project))
                .anyMatch(entry -> entry.validation().isEdisOfRecord());
    }

    private Optional<RunOfRecord> latestValidationOfRecord(TaskId task) {
        return validations.of(task).stream().filter(Validation::isOfRecord).reduce((_, later) -> later).map(RunOfRecord.class::cast);
    }
}
