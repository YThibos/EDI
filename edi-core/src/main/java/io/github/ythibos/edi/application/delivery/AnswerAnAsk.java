package io.github.ythibos.edi.application.delivery;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.delivery.OpenAsk;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.AskAnswered;
import io.github.ythibos.edi.domain.rule.Rule;

@Service
public class AnswerAnAsk {

    private final StepsAfterLanding stepsAfterLanding;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public AnswerAnAsk(StepsAfterLanding stepsAfterLanding, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.stepsAfterLanding = stepsAfterLanding;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void answer(CallKey.OfAStep call, AnswerToAnAsk answer, Actor actor) {
        transaction.executeWithoutResult(_ -> {
            OpenAsk ask = stepsAfterLanding.openAskNamed(call);
            requireNoWordGivenOn(ask);
            Instant now = clock.now();
            events.record(new AskAnswered(call.task(), call.number(), answer, ask.step().wording(), now), actor, now);
        });
    }

    private static void requireNoWordGivenOn(OpenAsk ask) {
        if (ask.isToBeCarriedOut()) {
            throw new Refusal(Rule.STEPS_AFTER_LANDING, "The captain already said do it to " + ask.step().call()
                    + ", so it takes no other answer; it shows under \"Checked for you\" with its evidence once it is done.");
        }
    }
}
