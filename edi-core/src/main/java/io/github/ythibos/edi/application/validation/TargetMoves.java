package io.github.ythibos.edi.application.validation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.BaseBranch;

@Component
public class TargetMoves {

    private static final Logger LOG = LoggerFactory.getLogger(TargetMoves.class);

    private final SteerWorker steering;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public TargetMoves(SteerWorker steering, Clock clock, TransactionTemplate transaction) {
        this.steering = steering;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void steerTheWorkerOf(Workplace workplace, BaseBranch target, String targetCommit, Actor actor) {
        try {
            transaction.execute(_ -> steering.baseMovedPast(workplace.task().id(), workplace.dispatch().branch().workKey(), target, targetCommit, actor,
                    clock.now())).ifPresent(steering::announced);
        } catch (RuntimeException unsteered) {
            LOG.warn("The worker of {} could not be told that {} moved: {}", workplace.task().id(), target, unsteered.getMessage());
        }
    }
}
