package io.github.ythibos.edi.web.validation;

import java.util.List;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.validation.AnswerFindings;
import io.github.ythibos.edi.application.validation.StartValidation;
import io.github.ythibos.edi.application.validation.TaskValidations;
import io.github.ythibos.edi.application.validation.ValidationStatusQuery;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.validation.FindingAnswer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.RequestValues;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class ValidationController {

    private final StartValidation startValidation;
    private final AnswerFindings answerFindings;
    private final ValidationStatusQuery status;

    ValidationController(StartValidation startValidation, AnswerFindings answerFindings, ValidationStatusQuery status) {
        this.startValidation = startValidation;
        this.answerFindings = answerFindings;
        this.status = status;
    }

    @PostMapping("/api/validations")
    @ResponseStatus(HttpStatus.CREATED)
    Confirmation validate(Caller caller) {
        WorkerId worker = caller.requireWorker("edi validate");
        return new Confirmation.Validating(startValidation.validateTheCopyOf(worker.task(), caller.actor()));
    }

    @PostMapping("/api/validations/answers")
    Confirmation answer(@RequestBody FindingsAnswerRequest request, Caller caller) {
        WorkerId worker = caller.requireWorker("edi validation answer");
        StageName stage = StageName.named(RequestValues.required(request.stage(), "stage"));
        FindingAnswer answer = answerOf(request);
        List<Integer> numbers = Objects.requireNonNullElse(request.findings(), List.of());
        Validation answered = answerFindings.answer(worker.task(), stage, numbers, answer, caller.actor());
        return new Confirmation.FindingsAnswered(answered, stage, numbers, answer);
    }

    @GetMapping("/api/tasks/{reference}/validations")
    TaskValidations validationsOf(@PathVariable String reference) {
        return status.of(TaskReference.parse(reference));
    }

    private static FindingAnswer answerOf(FindingsAnswerRequest request) {
        return new FindingAnswer(FindingAnswer.Kind.named(RequestValues.required(request.answer(), "answer")), request.why());
    }
}
