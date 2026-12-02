package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.SteerWorker.StoredSteer;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskState;

@Component
public class BaseMoves {

    private final TaskStore tasks;
    private final SteerWorker steering;

    public BaseMoves(TaskStore tasks, SteerWorker steering) {
        this.tasks = tasks;
        this.steering = steering;
    }

    public List<StoredSteer> afterTheMergeOf(Task merged, MergeRequestView request, Actor actor, Instant at) {
        return handedOverBesides(merged).stream()
                .map(other -> steering.baseMovedUnder(other.id(), request, actor, at))
                .flatMap(Optional::stream)
                .toList();
    }

    private List<Task> handedOverBesides(Task merged) {
        return tasks.inState(TaskState.IN_FLIGHT).stream()
                .filter(other -> other.stage().isHandedOver())
                .filter(other -> other.intake().sharesAProjectWith(merged.intake()))
                .toList();
    }
}
