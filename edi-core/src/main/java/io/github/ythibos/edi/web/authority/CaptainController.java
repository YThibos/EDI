package io.github.ythibos.edi.web.authority;

import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.authority.CaptainsWordEvidence;
import io.github.ythibos.edi.domain.authority.Authorisation;
import io.github.ythibos.edi.domain.authority.CaptainMessages;
import io.github.ythibos.edi.domain.authority.DialogAnswer;
import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;

@RestController
@RegisterReflectionForBinding({TypedMessage.class, DialogAnswer.class})
class CaptainController {

    private final CaptainsWordEvidence evidence;

    CaptainController(CaptainsWordEvidence evidence) {
        this.evidence = evidence;
    }

    @PostMapping("/api/captain/said")
    Confirmation said(@RequestBody SaidRequest request, Caller caller) {
        caller.requirePrimary("edi captain said");
        return new Confirmation.CaptainHeard(heard(request, caller));
    }

    private Authorisation heard(SaidRequest request, Caller caller) {
        if (request.concernedPlan() == null) {
            return evidence.record(caller.callingSession(), request.citation(), request.concernedTask(), request.act(), caller.actor());
        }
        if (request.concernedTask() != null) {
            throw new IllegalArgumentException("A word is on one task or on one plan, so --plan and --task do not go together.");
        }
        return evidence.recordOnPlan(caller.callingSession(), request.citation(), request.concernedPlan(), request.act());
    }

    @GetMapping("/api/captain/messages")
    CaptainMessages messages(Caller caller) {
        caller.requireThePrimaryOrTheTerminal("edi captain messages");
        return evidence.messages(caller.callingSession());
    }
}
