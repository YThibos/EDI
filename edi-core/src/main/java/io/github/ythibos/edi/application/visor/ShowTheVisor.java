package io.github.ythibos.edi.application.visor;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventRecorded;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.adapter.visor.VisorFile;
import io.github.ythibos.edi.application.fleet.FleetSnapshotQuery;
import io.github.ythibos.edi.domain.visor.Visor;
import io.github.ythibos.edi.domain.worker.Worker;

@Component
public class ShowTheVisor implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(ShowTheVisor.class);

    private final FleetSnapshotQuery fleet;
    private final WorkerStore workers;
    private final VisorFile file;
    private final TransactionTemplate transaction;
    private final ExecutorService runs = Executors.newVirtualThreadPerTaskExecutor();
    private boolean coreStopped;

    public ShowTheVisor(FleetSnapshotQuery fleet, WorkerStore workers, VisorFile file, TransactionTemplate transaction) {
        this.fleet = fleet;
        this.workers = workers;
        this.file = file;
        this.transaction = transaction;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void coreStarted() {
        show();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void fleetChanged(EventRecorded recorded) {
        runs.submit(this::show);
    }

    @Scheduled(fixedDelay = 10, initialDelay = 10, timeUnit = TimeUnit.SECONDS)
    public void show() {
        tryToShow(this::showWhatTheFleetCalls);
    }

    @EventListener(ContextClosedEvent.class)
    public synchronized void coreStopping() {
        coreStopped = true;
        tryToShow(() -> file.show(Visor.IDLE));
    }

    @Override
    public void close() {
        runs.close();
    }

    private void tryToShow(Runnable showing) {
        try {
            showing.run();
        } catch (RuntimeException unwritten) {
            LOG.warn("The visor could not be shown: {}", unwritten.getMessage());
        }
    }

    private synchronized void showWhatTheFleetCalls() {
        if (!coreStopped) {
            file.show(visorOfTheFleet());
        }
    }

    private Visor visorOfTheFleet() {
        int waitingOnTheCaptain = fleet.snapshot().waiting().count();
        return Visor.showing(waitingOnTheCaptain, busyWorkers());
    }

    private int busyWorkers() {
        return (int) transaction.execute(_ -> workers.serving()).stream().filter(Worker::isBusy).count();
    }
}
