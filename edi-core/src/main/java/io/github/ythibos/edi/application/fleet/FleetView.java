package io.github.ythibos.edi.application.fleet;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.primary.PrimaryWait;
import io.github.ythibos.edi.domain.statusline.ContextUse;
import io.github.ythibos.edi.domain.statusline.UsageReading;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerHealth;

public record FleetView(Instant seenAt, List<WorkerInView> workers, PrimaryWait primaryWait, Optional<UsageReading> usage) {

    public FleetView {
        workers = List.copyOf(workers);
    }

    public record WorkerInView(Worker worker, Task task, WorkerHealth health, Optional<ContextUse> context, List<String> lastLines) {

        public WorkerInView {
            lastLines = List.copyOf(lastLines);
        }
    }
}
