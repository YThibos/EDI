package io.github.ythibos.edi.application.validation;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.validation.TaskValidations.Reading;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.Validation;

@Service
public class ValidationStatusQuery {

    private final TaskStore tasks;
    private final ValidationStore validations;
    private final ReviewerStore reviewers;
    private final ReviewQueue queue;
    private final TransactionTemplate transaction;

    public ValidationStatusQuery(TaskStore tasks, ValidationStore validations, ReviewerStore reviewers, ReviewQueue queue, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.validations = validations;
        this.reviewers = reviewers;
        this.queue = queue;
        this.transaction = transaction;
    }

    public TaskValidations of(TaskReference reference) {
        return transaction.execute(_ -> recordedOf(tasks.get(reference)));
    }

    private TaskValidations recordedOf(Task task) {
        return new TaskValidations(task.id(), validations.inShadowOf(task.id()), validations.of(task.id()).stream().map(this::readingOf).toList());
    }

    private Reading readingOf(Validation validation) {
        return Reading.unreviewed(validation).reviewedBy(reviewers.latestOf(validation.id(), ReviewerKind.READER))
                .runBy(reviewers.latestOf(validation.id(), ReviewerKind.END_TO_END))
                .startedAgainAfter(cutOffBeforeTheLatestOf(validation))
                .publishedAs(validations.publicationOf(validation.id()))
                .waiting(validation.isRunning() ? queue.waitOf(validation.id()) : Optional.empty());
    }

    private List<Reviewer> cutOffBeforeTheLatestOf(Validation validation) {
        return Arrays.stream(ReviewerKind.values())
                .map(kind -> reviewers.everyAttemptOf(validation.id(), kind))
                .flatMap(attempts -> attempts.stream().limit(Math.max(0, attempts.size() - 1)))
                .toList();
    }
}
