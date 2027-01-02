package io.github.ythibos.edi.application.supervision;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.NoticeStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.TaskPriorities;
import io.github.ythibos.edi.application.worker.WorkerList;
import io.github.ythibos.edi.application.worker.WorkerListQuery;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.UrgentOnASmallerModel;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskPriority;
import io.github.ythibos.edi.domain.worker.NoticeKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerNotice;

@Service
public class NoticeUrgentWorkOnASmallerModel {

    private final WorkerListQuery workers;
    private final CurrentRoutes routes;
    private final TaskPriorities priorities;
    private final DispatchStore dispatches;
    private final NoticeStore notices;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public NoticeUrgentWorkOnASmallerModel(WorkerListQuery workers, CurrentRoutes routes, TaskPriorities priorities, DispatchStore dispatches,
            NoticeStore notices, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.workers = workers;
        this.routes = routes;
        this.priorities = priorities;
        this.dispatches = dispatches;
        this.notices = notices;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void notice() {
        List<BelowTheUrgentModel> unnoticed = unnoticedBelowTheUrgentModel(workers.serving());
        routes.readThePrioritiesOf(unnoticed.stream().map(BelowTheUrgentModel::task).toList());
        unnoticed.stream().filter(below -> priorities.of(below.task()) == TaskPriority.URGENT).forEach(this::noticed);
    }

    private List<BelowTheUrgentModel> unnoticedBelowTheUrgentModel(WorkerList serving) {
        return transaction.execute(_ -> serving.entries().stream()
                .filter(entry -> entry.health().stillServes())
                .flatMap(entry -> belowTheUrgentModel(entry.worker()).stream())
                .filter(below -> !notices.wasNoticed(below.worker().id(), below.notice()))
                .filter(below -> routes.wordForASmallerModelOn(below.task()).isEmpty())
                .toList());
    }

    private Optional<BelowTheUrgentModel> belowTheUrgentModel(Worker worker) {
        return routes.urgentRouteAbove(worker.route(), worker.category()).map(urgent -> new BelowTheUrgentModel(worker, urgent, isHeldBelow(worker)));
    }

    private boolean isHeldBelow(Worker worker) {
        return dispatches.of(worker.id().task()).filter(routes::isHeldBelowTheUrgentModel).isPresent();
    }

    private void noticed(BelowTheUrgentModel below) {
        transaction.executeWithoutResult(_ -> {
            Instant now = clock.now();
            notices.notice(below.worker().id(), below.notice(), now);
            events.record(new UrgentOnASmallerModel(below.task(), below.worker().id(), below.worker().route(), below.urgent(), below.heldByAnOverride()), Actor.CORE, now);
        });
    }

    private record BelowTheUrgentModel(Worker worker, Route urgent, boolean heldByAnOverride) {

        TaskId task() {
            return worker.id().task();
        }

        WorkerNotice notice() {
            return new WorkerNotice(NoticeKind.URGENT_ON_A_SMALLER_MODEL, worker.launchedAt());
        }
    }
}
