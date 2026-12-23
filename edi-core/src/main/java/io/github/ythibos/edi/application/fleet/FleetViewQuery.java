package io.github.ythibos.edi.application.fleet;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.fleet.FleetView.WorkerInView;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.primary.PrimaryWaitQuery;
import io.github.ythibos.edi.application.statusline.StatusLineReadings;
import io.github.ythibos.edi.application.worker.MirrorWorker;
import io.github.ythibos.edi.application.worker.WorkerList;
import io.github.ythibos.edi.application.worker.WorkerListQuery;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;

@Service
public class FleetViewQuery {

    private final WorkerListQuery workers;
    private final TaskStore tasks;
    private final MirrorWorker mirrors;
    private final StatusLineReadings readings;
    private final PrimaryWaitQuery waits;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public FleetViewQuery(WorkerListQuery workers, TaskStore tasks, MirrorWorker mirrors, StatusLineReadings readings, PrimaryWaitQuery waits,
            Clock clock, TransactionTemplate transaction) {
        this.workers = workers;
        this.tasks = tasks;
        this.mirrors = mirrors;
        this.readings = readings;
        this.waits = waits;
        this.clock = clock;
        this.transaction = transaction;
    }

    public FleetView view() {
        return new FleetView(clock.now(), workersInView(), waits.current(), readings.latestUsage());
    }

    private List<WorkerInView> workersInView() {
        List<WorkerList.Entry> serving = workers.serving().entries();
        Map<TaskId, Task> served = tasksServedBy(serving);
        return serving.stream().map(entry -> inView(entry, served.get(entry.worker().id().task()))).toList();
    }

    private Map<TaskId, Task> tasksServedBy(List<WorkerList.Entry> serving) {
        return transaction.execute(_ -> serving.stream()
                .map(entry -> tasks.get(entry.worker().id().task()))
                .collect(Collectors.toMap(Task::id, Function.identity(), (first, _) -> first)));
    }

    private WorkerInView inView(WorkerList.Entry entry, Task task) {
        Worker worker = entry.worker();
        List<String> lastLines = entry.health().isDead() ? List.of() : mirrors.lastLinesOf(worker);
        return new WorkerInView(worker, task, entry.health(), readings.contextOf(worker.id()), lastLines);
    }
}
