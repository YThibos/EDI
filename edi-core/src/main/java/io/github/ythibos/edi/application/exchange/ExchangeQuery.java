package io.github.ythibos.edi.application.exchange;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.ExchangeClone;
import io.github.ythibos.edi.adapter.home.InvalidConfiguration;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.store.ExchangeStore;
import io.github.ythibos.edi.domain.exchange.ExchangeView.UnreadMessage;
import io.github.ythibos.edi.domain.exchange.ExchangeView;
import io.github.ythibos.edi.domain.exchange.ExchangeStanding;
import io.github.ythibos.edi.domain.exchange.ExchangeReading;
import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.exchange.ExchangeOutage;
import io.github.ythibos.edi.adapter.home.ExchangeSetup;
import io.github.ythibos.edi.domain.exchange.MessageFile;

@Service
public class ExchangeQuery {

    private final MachineProfile machine;
    private final CheckTheExchange check;
    private final ExchangeClone clone;
    private final ExchangeStore exchange;
    private final TransactionTemplate transaction;

    public ExchangeQuery(MachineProfile machine, CheckTheExchange check, ExchangeClone clone, ExchangeStore exchange, TransactionTemplate transaction) {
        this.machine = machine;
        this.check = check;
        this.clone = clone;
        this.exchange = exchange;
        this.transaction = transaction;
    }

    public ExchangeView unread() {
        return machine.exchange().<ExchangeView>map(this::unreadAfterACheck).orElseGet(ExchangeView.NotSetUp::new);
    }

    public Optional<ExchangeStanding> standing() {
        try {
            return machine.exchange().map(_ -> transaction.execute(_ -> new ExchangeStanding.Known(exchange.unconfirmed(), exchange.openOutage())));
        } catch (InvalidConfiguration unreadable) {
            return Optional.of(new ExchangeStanding.Unreadable(unreadable.getMessage()));
        }
    }

    private ExchangeView.Unread unreadAfterACheck(ExchangeSetup setup) {
        ExchangeReading reading = check.checkNow(setup);
        return new ExchangeView.Unread(setup.own(), outageIn(reading), reading.unread().stream().map(message -> withItsText(setup, message)).toList());
    }

    private static Optional<ExchangeOutage> outageIn(ExchangeReading reading) {
        return reading instanceof ExchangeReading.Unreachable unreachable ? Optional.of(unreachable.outage()) : Optional.empty();
    }

    private UnreadMessage withItsText(ExchangeSetup setup, ExchangeMessage message) {
        return new UnreadMessage(message, clone.textOf(setup.localClone(), new MessageFile(message.sender(), message.name())).orElse(""));
    }
}
