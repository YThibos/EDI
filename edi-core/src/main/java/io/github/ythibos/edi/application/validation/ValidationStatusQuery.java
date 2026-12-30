package io.github.ythibos.edi.application.validation;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Pipeline;
import io.github.ythibos.edi.application.validation.TaskValidations.Reading;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.validation.ReviewerKind;

@Service
public class ValidationStatusQuery {

    private final TaskStore tasks;
    private final ValidationStore validations;
    private final ReviewerStore reviewers;
    private final WorkerContext context;
    private final Pipeline pipeline;
    private final TransactionTemplate transaction;

    public ValidationStatusQuery(TaskStore tasks, ValidationStore validations, ReviewerStore reviewers, WorkerContext context, Pipeline pipeline,
            TransactionTemplate transaction) {
        this.tasks = tasks;
        this.validations = validations;
        this.reviewers = reviewers;
        this.context = context;
        this.pipeline = pipeline;
        this.transaction = transaction;
    }

    public TaskValidations of(TaskReference reference) {
        TaskValidations recorded = transaction.execute(_ -> recordedOf(tasks.get(reference)));
        if (recorded.validations().stream().allMatch(reading -> reading.validation().isOfRecord())) {
            return recorded;
        }
        Workplace workplace = transaction.execute(_ -> context.of(recorded.task()));
        return new TaskValidations(recorded.task(), recorded.validations().stream()
                .map(reading -> besideTheReviewOfNoMistakes(reading, workplace))
                .toList());
    }

    private TaskValidations recordedOf(Task task) {
        return new TaskValidations(task.id(), validations.of(task.id()).stream()
                .map(validation -> Reading.unreviewed(validation).reviewedBy(reviewers.latestOf(validation.id(), ReviewerKind.READER))
                        .runBy(reviewers.latestOf(validation.id(), ReviewerKind.END_TO_END))
                        .publishedAs(validations.publicationOf(validation.id())))
                .toList());
    }

    private Reading besideTheReviewOfNoMistakes(Reading reading, Workplace workplace) {
        if (reading.validation().isOfRecord()) {
            return reading;
        }
        return reading.besidePipelineFindings(pipeline.reviewFindingsAt(workplace.validatedBranch(), reading.validation().head()));
    }
}
