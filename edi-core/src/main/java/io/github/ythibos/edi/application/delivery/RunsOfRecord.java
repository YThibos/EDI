package io.github.ythibos.edi.application.delivery;

import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.PipelineRunStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.validation.NoValidationYet;
import io.github.ythibos.edi.domain.validation.RunOfRecord;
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

    public Optional<RunOfRecord> latestOf(TaskId id) {
        Task task = tasks.get(id);
        return task.intake().projects().stream().findFirst().flatMap(this::validatedByEdi)
                .map(project -> latestValidationOfRecord(task, project))
                .orElseGet(() -> runs.latestOf(id).map(RunOfRecord.class::cast));
    }

    public boolean isRunningFor(TaskId task) {
        return latestOf(task).filter(RunOfRecord::isRunning).isPresent();
    }

    public boolean isUnderWayFor(TaskId task) {
        return latestOf(task).filter(RunOfRecord::isUnderWay).isPresent();
    }

    private Optional<ProjectEntry> validatedByEdi(ProjectName project) {
        return registry.entries().stream()
                .filter(entry -> entry.project().name().equals(project))
                .filter(entry -> entry.validation().isEdisOfRecord())
                .findFirst();
    }

    private Optional<RunOfRecord> latestValidationOfRecord(Task task, ProjectEntry project) {
        return validations.of(task.id()).stream()
                .filter(Validation::isOfRecord)
                .reduce((_, later) -> later)
                .map(RunOfRecord.class::cast)
                .or(() -> noValidationYetOf(task, project));
    }

    private static Optional<RunOfRecord> noValidationYetOf(Task task, ProjectEntry project) {
        return deliversADraftForReview(task, project) ? Optional.of(new NoValidationYet(task.id())) : Optional.empty();
    }

    private static boolean deliversADraftForReview(Task task, ProjectEntry project) {
        return task.intake().kind() == TaskKind.SHIP && task.intake().deliveryOr(project.delivery()) == DeliveryMode.DRAFT_REVIEW;
    }
}
