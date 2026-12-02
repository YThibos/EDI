package io.github.ythibos.edi.application.validation;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.domain.validation.ValidationId;

@Component
public class ValidationQueue implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(ValidationQueue.class);
    private static final Duration PATIENCE_AT_A_STOP = Duration.ofSeconds(30);

    private final VerifyStage verifyStage;
    private final ValidationStore validations;
    private final TransactionTemplate transaction;
    private final ExecutorService oneAtATime = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("validation").factory());
    private final Set<ValidationId> queued = ConcurrentHashMap.newKeySet();

    public ValidationQueue(VerifyStage verifyStage, ValidationStore validations, TransactionTemplate transaction) {
        this.verifyStage = verifyStage;
        this.validations = validations;
        this.transaction = transaction;
    }

    public void verify(ValidationId validation) {
        if (queued.add(validation)) {
            oneAtATime.submit(() -> verifyInTurn(validation));
        }
    }

    public void resumeTheUnfinished() {
        transaction.execute(_ -> validations.verifying()).forEach(this::verify);
    }

    @Override
    public void close() {
        oneAtATime.shutdownNow();
        try {
            oneAtATime.awaitTermination(PATIENCE_AT_A_STOP.toSeconds(), TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void verifyInTurn(ValidationId validation) {
        try {
            verifyStage.verify(validation);
        } catch (RuntimeException failed) {
            settleTheFailure(validation, failed);
        } finally {
            queued.remove(validation);
        }
    }

    private void settleTheFailure(ValidationId validation, RuntimeException failed) {
        if (Thread.currentThread().isInterrupted()) {
            LOG.info("The Verify stage of {} stopped with the core and resumes from its record: {}", validation, failed.getMessage());
        } else {
            verifyStage.couldNotRun(validation, failed.getMessage());
        }
    }
}
