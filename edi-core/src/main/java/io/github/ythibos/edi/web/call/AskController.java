package io.github.ythibos.edi.web.call;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.delivery.AnswerAnAsk;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class AskController {

    private final AnswerAnAsk answerAnAsk;

    AskController(AnswerAnAsk answerAnAsk) {
        this.answerAnAsk = answerAnAsk;
    }

    @PostMapping("/api/calls/{call}/answer")
    Confirmation answer(@PathVariable String call, @RequestBody AskAnswerRequest request, Caller caller) {
        caller.requireTheCaptain("Answering an ask for the captain's word");
        CallKey.OfAStep step = CallKey.parseStep(call);
        AnswerToAnAsk answer = AnswerToAnAsk.named(request.answer());
        answerAnAsk.answer(step, answer, caller.actor());
        return new Confirmation.AskAnswered(step, answer);
    }
}
