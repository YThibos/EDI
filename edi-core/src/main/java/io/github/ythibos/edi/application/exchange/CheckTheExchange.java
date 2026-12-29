package io.github.ythibos.edi.application.exchange;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.ExchangeClone;
import io.github.ythibos.edi.adapter.git.ExchangeUnreachable;
import io.github.ythibos.edi.adapter.home.ExchangeSetup;
import io.github.ythibos.edi.adapter.home.InvalidConfiguration;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ExchangeStore;
import io.github.ythibos.edi.adapter.store.WakeStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.primary.PrimarySessions;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeMessageArrived;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeOutageBegan;
import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.exchange.ExchangeOutage;
import io.github.ythibos.edi.domain.exchange.ExchangeReading;
import io.github.ythibos.edi.domain.exchange.MessageFile;
import io.github.ythibos.edi.domain.exchange.MessageHeader;
import io.github.ythibos.edi.domain.exchange.MessageName;
import io.github.ythibos.edi.domain.exchange.ReadList;
import io.github.ythibos.edi.domain.wake.WakeKind;

@Component
public class CheckTheExchange implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(CheckTheExchange.class);

    private final MachineProfile machine;
    private final ExchangeClone clone;
    private final ExchangeStore exchange;
    private final EventLog events;
    private final WakeStore wakes;
    private final PrimarySessions sessions;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final ReentrantLock oneCheckAtATime = new ReentrantLock();
    private final AtomicReference<Instant> lastChecked = new AtomicReference<>(Instant.MIN);
    private final ExecutorService checks = Executors.newVirtualThreadPerTaskExecutor();

    public CheckTheExchange(MachineProfile machine, ExchangeClone clone, ExchangeStore exchange, EventLog events, WakeStore wakes,
            PrimarySessions sessions, Clock clock, TransactionTemplate transaction) {
        this.machine = machine;
        this.clone = clone;
        this.exchange = exchange;
        this.events = events;
        this.wakes = wakes;
        this.sessions = sessions;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Future<?> checkSoon() {
        return checks.submit(this::checkUnlessOneRuns);
    }

    @Scheduled(fixedDelayString = "${edi.exchange.round:PT30S}", initialDelayString = "${edi.exchange.round:PT30S}")
    public void checkWhenDue() {
        if (isDue()) {
            checkSoon();
        }
    }

    public boolean isDue() {
        try {
            return machine.exchange().filter(this::hasWaitedItsInterval).isPresent() && sessions.holder().isPresent();
        } catch (InvalidConfiguration unreadable) {
            LOG.warn("The exchange is not checked: {}", unreadable.getMessage());
            return false;
        }
    }

    public ExchangeReading checkNow(ExchangeSetup setup) {
        return inTurn(() -> checked(setup));
    }

    public <T> T inTurn(Supplier<T> work) {
        oneCheckAtATime.lock();
        try {
            return work.get();
        } finally {
            oneCheckAtATime.unlock();
        }
    }

    @Override
    public void close() {
        checks.close();
    }

    private void checkUnlessOneRuns() {
        if (!oneCheckAtATime.tryLock()) {
            return;
        }
        try {
            machine.exchange().ifPresent(this::checked);
        } catch (RuntimeException failed) {
            LOG.warn("The exchange check stopped and runs again when it is next due: {}", failed.getMessage());
        } finally {
            oneCheckAtATime.unlock();
        }
    }

    private boolean hasWaitedItsInterval(ExchangeSetup setup) {
        return !clock.now().isBefore(lastChecked.get().plus(setup.checkEvery()));
    }

    private ExchangeReading checked(ExchangeSetup setup) {
        lastChecked.set(clock.now());
        try {
            clone.fetch(setup);
        } catch (ExchangeUnreachable unreachable) {
            return transaction.execute(_ -> outageOf(unreachable.getMessage()));
        }
        ReadList read = clone.readListOf(setup);
        List<ExchangeMessage> found = unreadIn(setup, read);
        return transaction.execute(_ -> takenIn(found, read));
    }

    private ExchangeReading outageOf(String cause) {
        ExchangeOutage outage = exchange.openOutage().orElseGet(() -> begun(cause));
        return new ExchangeReading.Unreachable(outage, exchange.unconfirmed());
    }

    private ExchangeOutage begun(String cause) {
        ExchangeOutage outage = new ExchangeOutage(clock.now(), cause);
        exchange.open(outage);
        events.record(new ExchangeOutageBegan(outage), Actor.CORE, outage.since());
        return outage;
    }

    private List<ExchangeMessage> unreadIn(ExchangeSetup setup, ReadList read) {
        return clone.messagesBesidesOwn(setup).stream()
                .filter(file -> !read.confirms(file.name()))
                .flatMap(file -> addressedToThisInstance(setup, file).stream())
                .toList();
    }

    private Optional<ExchangeMessage> addressedToThisInstance(ExchangeSetup setup, MessageFile file) {
        return clone.textOf(setup.localClone(), file)
                .map(MessageHeader::of)
                .filter(header -> header.isAddressedTo(setup.own()))
                .map(header -> header.message(file.name(), file.branch()));
    }

    private ExchangeReading takenIn(List<ExchangeMessage> found, ReadList read) {
        Instant now = clock.now();
        endTheOutage(now);
        settleWhatIsConfirmed(read, now);
        found.stream().filter(message -> !exchange.wasNoticed(message.name())).forEach(message -> noticed(message, now));
        recordWhatIsStillInTheExchange(found);
        return new ExchangeReading.Reached(Stream.concat(found.stream(), noLongerInTheExchange()).toList());
    }

    private void endTheOutage(Instant now) {
        exchange.endTheOutage(now);
        wakes.settleEvery(WakeKind.EXCHANGE_UNREACHABLE, now);
    }

    private void settleWhatIsConfirmed(ReadList read, Instant now) {
        exchange.unconfirmed().stream()
                .map(ExchangeMessage::name)
                .filter(read::confirms)
                .forEach(confirmed -> settled(confirmed, now));
    }

    private void settled(MessageName confirmed, Instant now) {
        exchange.confirm(confirmed, now);
        wakes.settleTheArrivalOf(confirmed, now);
    }

    private void noticed(ExchangeMessage message, Instant now) {
        exchange.notice(message, now);
        events.record(new ExchangeMessageArrived(message), Actor.CORE, now);
    }

    private void recordWhatIsStillInTheExchange(List<ExchangeMessage> found) {
        Set<MessageName> present = found.stream().map(ExchangeMessage::name).collect(Collectors.toSet());
        exchange.unconfirmed().forEach(stored -> exchange.recordWhetherItIsInTheExchange(stored.name(), present.contains(stored.name())));
    }

    private Stream<ExchangeMessage> noLongerInTheExchange() {
        return exchange.unconfirmed().stream().filter(stored -> !stored.inTheExchange());
    }
}
