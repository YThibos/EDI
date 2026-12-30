package io.github.ythibos.edi.web.call;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.delivery.CheckSteps;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class StepCheckController {

    private final CheckSteps checkSteps;

    StepCheckController(CheckSteps checkSteps) {
        this.checkSteps = checkSteps;
    }

    @PostMapping("/api/calls/{call}/checked")
    Confirmation checked(@PathVariable String call, @RequestBody CheckRequest request, Caller caller) {
        caller.requirePrimary("edi step checked");
        CallKey.OfAStep step = CallKey.parseStep(call);
        StepCheck check = checkSteps.checked(step, request.command(), request.answer(), request.verdict(), caller.actor());
        return new Confirmation.StepChecked(step, check);
    }

    @PostMapping("/api/calls/{call}/not-checked")
    Confirmation notChecked(@PathVariable String call, @RequestBody NotCheckedRequest request, Caller caller) {
        caller.requirePrimary("edi step not-checked");
        CallKey.OfAStep step = CallKey.parseStep(call);
        checkSteps.notChecked(step, request.because(), caller.actor());
        return new Confirmation.StepNotChecked(step);
    }

    @PostMapping("/api/calls/{call}/put-back")
    Confirmation putBack(@PathVariable String call, Caller caller) {
        caller.requireTheCaptain("Putting a step back on the captain's list");
        CallKey.OfAStep step = CallKey.parseStep(call);
        checkSteps.putBack(step, caller.actor());
        return new Confirmation.StepPutBack(step);
    }
}
