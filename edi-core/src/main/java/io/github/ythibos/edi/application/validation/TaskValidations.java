package io.github.ythibos.edi.application.validation;

import java.util.List;

import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.Validation;

public record TaskValidations(TaskId task, List<Validation> validations) {

    public TaskValidations {
        validations = List.copyOf(validations);
    }
}
