package io.github.ythibos.edi.web.validation;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.validation.StartValidation;
import io.github.ythibos.edi.application.validation.TaskValidations;
import io.github.ythibos.edi.application.validation.ValidationStatusQuery;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class ValidationController {

    private final StartValidation startValidation;
    private final ValidationStatusQuery status;

    ValidationController(StartValidation startValidation, ValidationStatusQuery status) {
        this.startValidation = startValidation;
        this.status = status;
    }

    @PostMapping("/api/validations")
    @ResponseStatus(HttpStatus.CREATED)
    Confirmation validate(Caller caller) {
        WorkerId worker = caller.requireWorker("edi validate");
        return new Confirmation.Validating(startValidation.validateTheCopyOf(worker.task(), caller.actor()));
    }

    @GetMapping("/api/tasks/{reference}/validations")
    TaskValidations validationsOf(@PathVariable String reference) {
        return status.of(TaskReference.parse(reference));
    }
}
