package io.github.ythibos.edi.application.delivery;

import java.time.Instant;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.PipelineRunStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.application.worker.HandoverStages;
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
    private final HandoverStages handovers;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RequestStages(TaskStore tasks, PipelineRunStore runs, TaskStages stages, HandoverStages handovers, Clock clock,
            TransactionTemplate transaction) {
        this.tasks = tasks;
        this.runs = runs;
        this.stages = stages;
        this.handovers = handovers;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void observed(Delivery request) {
        if (request.isOpen()) {
            transaction.executeWithoutResult(_ -> movedWhileHandedOver(tasks.get(request.task()), request));
        }
    }

    private void movedWhileHandedOver(Task task, Delivery request) {
        if (task.stage().isHandedOver()) {
            movedAsTheForgeShows(task, request, clock.now());
        }
    }

    private void movedAsTheForgeShows(Task task, Delivery request, Instant now) {
        ForgeObserved view = request.asTheForgeShowsIt(runs.latestOf(task.id()));
        if (request.movedPastItsDeliveredHead()) {
            handovers.changed(task.id(), ChangeCause.REQUEST_HEAD_MOVED, Actor.CORE, now);
        } else if (readinessChangedFor(task, view)) {
            stages.moved(task, view, Actor.CORE, now);
        }
    }

    private static boolean readinessChangedFor(Task task, ForgeObserved view) {
        boolean ready = task.transitions().readinessGapsOf(view).isEmpty();
        return ready != (task.stage() == TaskStage.READY);
    }
}
