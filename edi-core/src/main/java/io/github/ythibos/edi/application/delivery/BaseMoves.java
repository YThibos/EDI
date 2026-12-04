package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.SteerWorker.StoredSteer;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.TaskState;

@Component
public class BaseMoves {

    private static final Logger LOG = LoggerFactory.getLogger(BaseMoves.class);

    private final TaskStore tasks;
    private final DeliveryStore deliveries;
    private final WorkerContext context;
    private final SteerWorker steering;

    public BaseMoves(TaskStore tasks, DeliveryStore deliveries, WorkerContext context, SteerWorker steering) {
        this.tasks = tasks;
        this.deliveries = deliveries;
        this.context = context;
        this.steering = steering;
    }

    public List<StoredSteer> afterTheMergeOf(MergeRequestView merged, Actor actor, Instant at) {
        return openRequestsOnTheBaseOf(merged).stream()
                .map(request -> steering.baseMovedUnder(request.task(), workKeyOf(request), merged, actor, at))
                .flatMap(Optional::stream)
                .toList();
    }

    private List<Delivery> openRequestsOnTheBaseOf(MergeRequestView merged) {
        return tasks.inState(TaskState.IN_FLIGHT).stream()
                .filter(BaseMoves::isHandedOverOrChanging)
                .flatMap(this::openRequestOf)
                .filter(request -> sharesTheRepositoryOf(request, merged))
                .filter(request -> targetsTheBaseOf(request, merged))
                .toList();
    }

    private static boolean isHandedOverOrChanging(Task task) {
        return task.stage().isHandedOver() || task.stage() == TaskStage.CHANGING;
    }

    private Stream<Delivery> openRequestOf(Task task) {
        return deliveries.of(task.id()).filter(Delivery::isOpen).stream();
    }

    private static boolean sharesTheRepositoryOf(Delivery request, MergeRequestView merged) {
        return request.address().repository().equals(merged.address().repository());
    }

    private boolean targetsTheBaseOf(Delivery request, MergeRequestView merged) {
        try {
            return merged.targets(request.target(context.of(request.task()).base()));
        } catch (Refusal unplaced) {
            LOG.warn("Could not tell whether the base of {} moved: {}", request.task(), unplaced.getMessage());
            return false;
        }
    }

    private WorkKey workKeyOf(Delivery request) {
        return context.of(request.task()).dispatch().branch().workKey();
    }
}
