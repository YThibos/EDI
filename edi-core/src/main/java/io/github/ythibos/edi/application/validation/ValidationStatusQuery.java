package io.github.ythibos.edi.application.validation;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.task.Task;

@Service
public class ValidationStatusQuery {

    private final TaskStore tasks;
    private final ValidationStore validations;
    private final TransactionTemplate transaction;

    public ValidationStatusQuery(TaskStore tasks, ValidationStore validations, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.validations = validations;
        this.transaction = transaction;
    }

    public TaskValidations of(TaskReference reference) {
        return transaction.execute(_ -> {
            Task task = tasks.get(reference);
            return new TaskValidations(task.id(), validations.of(task.id()));
        });
    }
}
