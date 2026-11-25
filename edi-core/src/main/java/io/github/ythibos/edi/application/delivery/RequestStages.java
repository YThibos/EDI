package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.PipelineRunStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.SteerWorker.StoredSteer;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.StageTrigger.ForgeObserved;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskStage;

@Component
public class RequestStages {

    private final TaskStore tasks;
    private final PipelineRunStore runs;
    private final TaskStages stages;
    private final SteerWorker steering;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RequestStages(TaskStore tasks, PipelineRunStore runs, TaskStages stages, SteerWorker steering, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.runs = runs;
        this.stages = stages;
        this.steering = steering;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void observed(Delivery request) {
        if (request.isOpen()) {
            transaction.execute(_ -> movedWhileHandedOver(tasks.get(request.task()), request)).ifPresent(steering::announced);
        }
    }

    private Optional<StoredSteer> movedWhileHandedOver(Task task, Delivery request) {
        return task.stage().isHandedOver() ? movedAsTheForgeShowsIt(task, request, clock.now()) : Optional.empty();
    }

    private Optional<StoredSteer> movedAsTheForgeShowsIt(Task task, Delivery request, Instant now) {
        if (request.movedPastItsDeliveredHead()) {
            return steering.changedWithoutItsWorker(task.id(), ChangeCause.REQUEST_HEAD_MOVED, Actor.CORE, now);
        }
        ForgeObserved view = request.asTheForgeShowsIt(runs.latestOf(task.id()));
        if (readinessChangedFor(task, view)) {
            stages.moved(task, view, Actor.CORE, now);
        }
        return Optional.empty();
    }

    private static boolean readinessChangedFor(Task task, ForgeObserved view) {
        boolean ready = task.transitions().readinessGapsOf(view).isEmpty();
        return ready != (task.stage() == TaskStage.READY);
    }
}
