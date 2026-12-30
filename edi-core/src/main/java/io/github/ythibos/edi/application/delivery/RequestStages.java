package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.SteerWorker.StoredSteer;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.StageTrigger.ForgeObserved;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;

@Component
public class RequestStages {

    private final TaskStore tasks;
    private final DeliveryStore deliveries;
    private final RunsOfRecord runs;
    private final ProjectRegistry registry;
    private final TaskStages stages;
    private final SteerWorker steering;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RequestStages(TaskStore tasks, DeliveryStore deliveries, RunsOfRecord runs, ProjectRegistry registry, TaskStages stages, SteerWorker steering, Clock clock,
            TransactionTemplate transaction) {
        this.tasks = tasks;
        this.deliveries = deliveries;
        this.runs = runs;
        this.registry = registry;
        this.stages = stages;
        this.steering = steering;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void observed(TaskId task) {
        transaction.execute(_ -> movedWhileHandedOver(tasks.get(task))).ifPresent(steering::announced);
    }

    private Optional<StoredSteer> movedWhileHandedOver(Task task) {
        return task.stage().isHandedOver() ? openRequestOf(task).flatMap(request -> movedAsTheForgeShowsIt(task, request, clock.now())) : Optional.empty();
    }

    private Optional<Delivery> openRequestOf(Task task) {
        return deliveries.of(task.id()).filter(Delivery::isOpen);
    }

    private Optional<StoredSteer> movedAsTheForgeShowsIt(Task task, Delivery request, Instant now) {
        if (request.movedPastItsDeliveredHead()) {
            return steering.changedWithoutItsWorker(task.id(), ChangeCause.REQUEST_HEAD_MOVED, Actor.CORE, now);
        }
        ForgeObserved view = request.asTheForgeShowsIt(whatHoldsTheReviewOf(task, request), releaseLabelsOf(task));
        if (readinessChangedFor(task, view)) {
            stages.moved(task, view, Actor.CORE, now);
        }
        return Optional.empty();
    }

    private Optional<String> whatHoldsTheReviewOf(Task task, Delivery request) {
        return runs.latestOf(task.id()).flatMap(run -> run.whatHoldsTheReview(request));
    }

    private Optional<ReleaseLabels> releaseLabelsOf(Task task) {
        return registry.entryOf(task.intake().projects().getFirst()).labelsForItsRelease();
    }

    private static boolean readinessChangedFor(Task task, ForgeObserved view) {
        boolean ready = task.transitions().readinessGapsOf(view).isEmpty();
        return ready != (task.stage() == TaskStage.READY);
    }
}
