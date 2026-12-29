package io.github.ythibos.edi.application.call;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.application.delivery.StepsAfterLanding;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.event.Actor;

@Service
public class TickACall {

    private final StepsAfterLanding stepsAfterLanding;

    public TickACall(StepsAfterLanding stepsAfterLanding) {
        this.stepsAfterLanding = stepsAfterLanding;
    }

    public CallKey tick(CallKey call, Actor actor, String verbatim) {
        switch (call) {
            case CallKey.OfAStep step -> stepsAfterLanding.close(step.task(), step.number(), verbatim, actor);
            case CallKey.OfTheSteps steps -> stepsAfterLanding.closeEveryOpenStep(steps.task(), verbatim, actor);
            case CallKey.OfATicket ticket -> stepsAfterLanding.closeEveryOpenStepOfTheTicket(ticket.key(), verbatim, actor);
        }
        return call;
    }
}
