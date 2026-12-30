package io.github.ythibos.edi.application.validation;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.validation.TaskValidations.Reading;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.validation.ReviewerKind;

@Service
public class ValidationStatusQuery {

    private final TaskStore tasks;
    private final ValidationStore validations;
    private final ReviewerStore reviewers;
    private final TransactionTemplate transaction;

    public ValidationStatusQuery(TaskStore tasks, ValidationStore validations, ReviewerStore reviewers, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.validations = validations;
        this.reviewers = reviewers;
        this.transaction = transaction;
    }

    public TaskValidations of(TaskReference reference) {
        return transaction.execute(_ -> recordedOf(tasks.get(reference)));
    }

    private TaskValidations recordedOf(Task task) {
        return new TaskValidations(task.id(), validations.inShadowOf(task.id()), validations.of(task.id()).stream()
                .map(validation -> Reading.unreviewed(validation).reviewedBy(reviewers.latestOf(validation.id(), ReviewerKind.READER))
                        .runBy(reviewers.latestOf(validation.id(), ReviewerKind.END_TO_END))
                        .publishedAs(validations.publicationOf(validation.id())))
                .toList());
    }
}
