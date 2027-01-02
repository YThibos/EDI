package io.github.ythibos.edi.application.worker;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.port.WorkerRuntime.PaneReading;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerAskedToTrust;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerLaunchFailed;
import io.github.ythibos.edi.domain.worker.PaneState;
import io.github.ythibos.edi.domain.worker.Worker;

@Service
public class NoticeMissedLaunches {

    static final Duration PATIENCE = Duration.ofMinutes(2);

    private final WorkerStore workers;
    private final WorkerRuntime runtime;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public NoticeMissedLaunches(WorkerStore workers, WorkerRuntime runtime, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.workers = workers;
        this.runtime = runtime;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public List<Worker> notice() {
        List<Worker> awaited = transaction.execute(_ -> workers.serving().stream().filter(Worker::awaitsItsFirstHook).toList());
        return awaited.stream().flatMap(worker -> stoppedAtItsLaunch(worker).stream()).toList();
    }

    private Optional<Worker> stoppedAtItsLaunch(Worker worker) {
        Optional<PaneReading> pane = paneOf(worker);
        Optional<String> directoryToTrust = pane.flatMap(PaneReading::directoryToTrust);
        if (directoryToTrust.isPresent()) {
            return askedToTrust(worker, directoryToTrust.get());
        }
        if (worker.missedItsLaunch(clock.now(), PATIENCE)) {
            return recordedFailed(worker, new WorkerLaunchFailed(worker.id().task(), worker.id(), pane.map(PaneReading::state).orElse(PaneState.UNKNOWN)));
        }
        return Optional.empty();
    }

    private Optional<PaneReading> paneOf(Worker worker) {
        return runtime.isRunning(worker.window()) ? Optional.of(runtime.peek(worker.window())) : Optional.empty();
    }

    private Optional<Worker> askedToTrust(Worker worker, String directory) {
        boolean alreadyRaised = transaction.execute(_ -> isRaised(worker, directory));
        return alreadyRaised ? Optional.empty() : recordedFailed(worker, new WorkerAskedToTrust(worker.id().task(), worker.id(), directory));
    }

    private boolean isRaised(Worker worker, String directory) {
        return events.ofTask(worker.id().task()).stream()
                .filter(event -> event.type().equals(WorkerAskedToTrust.class.getSimpleName()))
                .filter(event -> worker.id().toString().equals(event.text("worker")))
                .anyMatch(event -> directory.equals(event.text("directory")));
    }

    private Optional<Worker> recordedFailed(Worker read, DomainEvent why) {
        return transaction.execute(_ -> workers.get(read.id()).filter(Worker::awaitsItsFirstHook).map(worker -> {
            Instant now = clock.now();
            Worker failed = worker.launchFailed(now);
            workers.update(failed);
            events.record(why, Actor.CORE, now);
            return failed;
        }));
    }
}
