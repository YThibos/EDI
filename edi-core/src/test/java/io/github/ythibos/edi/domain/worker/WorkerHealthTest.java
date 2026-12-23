package io.github.ythibos.edi.domain.worker;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class WorkerHealthTest {

    private static final Instant NOW = Instant.parse("2026-12-22T09:00:00Z");

    @Test
    void stillServesWhileItLivesAndHasNeitherStoppedNorHandedItsWorkOver() {
        List<WorkerHealth> serving = List.of(new WorkerHealth.Starting(NOW), new WorkerHealth.Busy(NOW), new WorkerHealth.Idle(NOW),
                new WorkerHealth.Waiting(NOW), new WorkerHealth.LimitParked(new UsageLimit("five-hour", NOW)), new WorkerHealth.ContextFull(NOW),
                new WorkerHealth.StoppedOnAnError(new ErrorStop(NOW, "API Error: 500")));
        List<WorkerHealth> gone = List.of(new WorkerHealth.Stopped(NOW), new WorkerHealth.LaunchFailed(NOW), new WorkerHealth.Finished(),
                new WorkerHealth.Dead(DeathCause.WINDOW_CLOSED));

        assertThat(serving).allMatch(WorkerHealth::stillServes);
        assertThat(gone).noneMatch(WorkerHealth::stillServes);
    }
}
