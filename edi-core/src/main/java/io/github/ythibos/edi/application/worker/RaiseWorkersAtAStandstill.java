package io.github.ythibos.edi.application.worker;

import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.LoggedEvent;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerSilentSinceLaunch;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStillStoppedOnAnError;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStoppedOnAnError;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.SupervisionRules;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerHealth;

@Service
public class RaiseWorkersAtAStandstill {

    private static final Set<String> ERROR_STOP_RAISES = Set.of(WorkerStoppedOnAnError.class.getSimpleName(), WorkerStillStoppedOnAnError.class.getSimpleName());
    private static final Set<String> SILENCE_RAISES = Set.of(WorkerSilentSinceLaunch.class.getSimpleName());

    private final WorkerListQuery workers;
    private final EventLog events;
    private final MachineProfile machine;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RaiseWorkersAtAStandstill(WorkerListQuery workers, EventLog events, MachineProfile machine, Clock clock, TransactionTemplate transaction) {
        this.workers = workers;
        this.events = events;
        this.machine = machine;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void raise() {
        WorkerList serving = workers.serving();
        SupervisionRules rules = machine.supervision();
        transaction.executeWithoutResult(_ -> {
            Instant now = clock.now();
            serving.entries().forEach(entry -> {
                remindOfItsErrorStop(entry, rules, now);
                raiseItsSilence(entry, rules, now);
            });
        });
    }

    private void remindOfItsErrorStop(WorkerList.Entry entry, SupervisionRules rules, Instant now) {
        if (entry.health() instanceof WorkerHealth.StoppedOnAnError(ErrorStop stop) && rules.remindsAgain(lastRaisedOf(entry.worker(), stop), now)) {
            events.record(new WorkerStillStoppedOnAnError(entry.worker().id().task(), entry.worker().id(), stop), Actor.CORE, now);
        }
    }

    private Instant lastRaisedOf(Worker worker, ErrorStop stop) {
        return raisesOf(worker, ERROR_STOP_RAISES)
                .filter(at -> !at.isBefore(stop.endedAt()))
                .max(Comparator.naturalOrder())
                .orElse(stop.endedAt());
    }

    private Stream<Instant> raisesOf(Worker worker, Set<String> raises) {
        return events.ofTask(worker.id().task()).stream()
                .filter(event -> raises.contains(event.type()))
                .filter(event -> worker.id().toString().equals(event.text("worker")))
                .map(LoggedEvent::at);
    }

    private void raiseItsSilence(WorkerList.Entry entry, SupervisionRules rules, Instant now) {
        Worker worker = entry.worker();
        if (rules.isSilentAtItsWork(worker, entry.health()) && rules.silenceIsDue(worker, lastSilenceRaisedOf(worker), now)) {
            events.record(new WorkerSilentSinceLaunch(worker.id().task(), worker.id(), worker.launchedAt()), Actor.CORE, now);
        }
    }

    private Optional<Instant> lastSilenceRaisedOf(Worker worker) {
        return raisesOf(worker, SILENCE_RAISES).max(Comparator.naturalOrder());
    }
}
