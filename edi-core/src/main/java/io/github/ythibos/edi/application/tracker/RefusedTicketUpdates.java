package io.github.ythibos.edi.application.tracker;

import java.time.Instant;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.RuleFirings;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketUpdateRefused;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.rule.RuleFired;

@Component
public class RefusedTicketUpdates {

    private final EventLog events;
    private final RuleFirings firings;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RefusedTicketUpdates(EventLog events, RuleFirings firings, Clock clock, TransactionTemplate transaction) {
        this.events = events;
        this.firings = firings;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void recorded(TicketUpdateRefused refused) {
        transaction.executeWithoutResult(_ -> {
            Instant now = clock.now();
            events.record(refused, Actor.CORE, now);
            firings.record(RuleFired.warned(Rule.TICKET_UPDATE, Actor.CORE, refused.task(), refused.because()), now);
        });
    }
}
