package io.github.ythibos.edi.application.exchange;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.ExchangeClone;
import io.github.ythibos.edi.adapter.git.ExchangeUnreachable;
import io.github.ythibos.edi.adapter.home.ExchangeSetup;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ExchangeStore;
import io.github.ythibos.edi.adapter.store.WakeStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeMessageConfirmed;
import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.exchange.ExchangeReading;
import io.github.ythibos.edi.domain.exchange.MessageName;
import io.github.ythibos.edi.domain.rule.Rule;

@Service
public class ConfirmExchangeMessage {

    private final MachineProfile machine;
    private final CheckTheExchange check;
    private final ExchangeClone clone;
    private final ExchangeStore exchange;
    private final EventLog events;
    private final WakeStore wakes;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ConfirmExchangeMessage(MachineProfile machine, CheckTheExchange check, ExchangeClone clone, ExchangeStore exchange, EventLog events,
            WakeStore wakes, Clock clock, TransactionTemplate transaction) {
        this.machine = machine;
        this.check = check;
        this.clone = clone;
        this.exchange = exchange;
        this.events = events;
        this.wakes = wakes;
        this.clock = clock;
        this.transaction = transaction;
    }

    public ExchangeMessage confirm(MessageName name) {
        ExchangeSetup setup = machine.exchange().orElseThrow(() -> new Refusal(Rule.REQUEST_VALID,
                "No exchange is set up: the machine profile names none, so there is no message to confirm."));
        return check.inTurn(() -> confirmed(setup, name));
    }

    private ExchangeMessage confirmed(ExchangeSetup setup, MessageName name) {
        ExchangeMessage message = unreadCalled(setup, name);
        clone.confirm(setup, name);
        transaction.executeWithoutResult(_ -> recordTheConfirmation(name, clock.now()));
        return message;
    }

    private ExchangeMessage unreadCalled(ExchangeSetup setup, MessageName name) {
        ExchangeReading reading = check.checkNow(setup);
        if (reading instanceof ExchangeReading.Unreachable unreachable) {
            throw new ExchangeUnreachable(unreachable.outage().cause());
        }
        return reading.unread().stream()
                .filter(message -> message.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new Refusal(Rule.REQUEST_VALID, "No unread message called " + name + " is addressed to " + setup.own()
                        + " in the exchange: it is confirmed already, or no other instance's branch holds it; edi exchange lists the unread ones."));
    }

    private void recordTheConfirmation(MessageName name, Instant now) {
        exchange.confirm(name, now);
        wakes.settleTheArrivalOf(name, now);
        events.record(new ExchangeMessageConfirmed(name), Actor.PRIMARY, now);
    }
}
