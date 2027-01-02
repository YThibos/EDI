package io.github.ythibos.edi.application.visor;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.speech.SpeechChanged;
import io.github.ythibos.edi.adapter.store.EventRecorded;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.adapter.visor.VisorFile;
import io.github.ythibos.edi.application.delivery.RunsOfRecord;
import io.github.ythibos.edi.application.fleet.FleetSnapshotQuery;
import io.github.ythibos.edi.application.worker.WorkerListQuery;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.visor.Expression;
import io.github.ythibos.edi.domain.visor.Visor;
import io.github.ythibos.edi.domain.worker.Worker;

@Component
public class ShowTheVisor implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(ShowTheVisor.class);

    private final FleetSnapshotQuery fleet;
    private final WorkerStore workers;
    private final WorkerListQuery workerList;
    private final RunsOfRecord runsOfRecord;
    private final SpeakingOnTheVisor speaking;
    private final ExpressionsOnTheVisor expressions;
    private final VisorFile file;
    private final TransactionTemplate transaction;
    private final ApplicationEventPublisher publisher;
    private final ExecutorService runs = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService endings = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("visor-endings").factory());
    private volatile Visor shown = Visor.IDLE;
    private Future<?> nextEnding = CompletableFuture.completedFuture(null);
    private boolean coreStopped;

    public ShowTheVisor(FleetSnapshotQuery fleet, WorkerStore workers, WorkerListQuery workerList, RunsOfRecord runsOfRecord,
            SpeakingOnTheVisor speaking, ExpressionsOnTheVisor expressions, VisorFile file, TransactionTemplate transaction,
            ApplicationEventPublisher publisher) {
        this.fleet = fleet;
        this.workers = workers;
        this.workerList = workerList;
        this.runsOfRecord = runsOfRecord;
        this.speaking = speaking;
        this.expressions = expressions;
        this.file = file;
        this.transaction = transaction;
        this.publisher = publisher;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void coreStarted() {
        show();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void fleetChanged(EventRecorded recorded) {
        runs.submit(() -> follow(recorded.event()));
    }

    @EventListener
    public void speechChanged(SpeechChanged changed) {
        if (changed.condition() == SpeechCondition.SPEAKING) {
            runs.submit(() -> showAfter(expressions::end));
        } else {
            runs.submit(this::show);
        }
    }

    public void messageRead(Optional<Expression> answer) {
        showAfter(() -> expressions.messageRead(answer));
    }

    @Scheduled(fixedDelay = 10, initialDelay = 10, timeUnit = TimeUnit.SECONDS)
    public void followTheFleet() {
        show();
    }

    public Visor shown() {
        return shown;
    }

    public void show() {
        attempt("be shown", this::showWhatTheFleetCalls);
    }

    @EventListener(ContextClosedEvent.class)
    public synchronized void coreStopping() {
        coreStopped = true;
        attempt("be shown", () -> file.show(Visor.IDLE));
    }

    @Override
    public void close() {
        runs.close();
        endings.shutdownNow();
    }

    void follow(DomainEvent event) {
        showAfter(() -> expressions.eventRecorded(event));
    }

    private void showAfter(Runnable change) {
        attempt("take in an expression", change);
        show();
    }

    private static void attempt(String part, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException failed) {
            LOG.warn("The visor could not {}: {}", part, failed.getMessage());
        }
    }

    private List<Worker> servingWorkers() {
        return transaction.execute(_ -> workers.serving());
    }

    private boolean stillServes(Worker worker) {
        return workerList.judged(worker).health().stillServes();
    }

    private synchronized void showWhatTheFleetCalls() {
        if (!coreStopped) {
            Visor called = visorOfTheFleet();
            tellOfAChangeTo(called);
            file.show(expressions.over(speaking.over(called)));
            showAgainWhenTheExpressionEnds();
        }
    }

    private void tellOfAChangeTo(Visor called) {
        if (called != shown) {
            shown = called;
            publisher.publishEvent(new VisorChanged(called));
        }
    }

    private void showAgainWhenTheExpressionEnds() {
        nextEnding.cancel(false);
        expressions.leftOfTheShown().ifPresent(left -> nextEnding = endings.schedule(this::show, left.toMillis() + 1, TimeUnit.MILLISECONDS));
    }

    private Visor visorOfTheFleet() {
        int waitingOnTheCaptain = fleet.snapshot().waiting().count();
        return Visor.showing(waitingOnTheCaptain, isAnyWorkUnderWay());
    }

    private boolean isAnyWorkUnderWay() {
        return servingWorkers().stream()
                .filter(this::hasWorkUnderWay)
                .anyMatch(this::stillServes);
    }

    private boolean hasWorkUnderWay(Worker worker) {
        return worker.isBusy() || hasAValidationUnderWay(worker);
    }

    private boolean hasAValidationUnderWay(Worker worker) {
        return Boolean.TRUE.equals(transaction.execute(_ -> runsOfRecord.isUnderWayFor(worker.id().task())));
    }
}
