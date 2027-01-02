package io.github.ythibos.edi.application.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.PaneState;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerHealth;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

class LaunchWatchTest {

    @TempDir
    private Path directory;

    @Test
    void reportsALaunchWithNoHookAfterTwoMinutesOnceWithWhatThePaneShows() throws IOException {
        TestHome home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        Worker silent = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        Worker started = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-horn", "harness", "HRN-4"), CategoryId.IMPLEMENTATION);
        home.workerHooks().sessionStarted(started.id(), started.session(), null);
        home.runtime().showing(PaneState.DIALOG_TRUST);

        home.clock().advance(Duration.ofMinutes(2).minusSeconds(1));
        assertThat(home.noticeMissedLaunches().notice()).isEmpty();
        home.clock().advance(Duration.ofSeconds(1));
        assertThat(home.noticeMissedLaunches().notice()).extracting(Worker::id).containsExactly(silent.id());
        home.clock().advance(Duration.ofMinutes(10));
        assertThat(home.noticeMissedLaunches().notice()).isEmpty();

        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).containsOnlyOnce("WorkerLaunchFailed");
        assertThat(home.jdbc().sql("select json_extract(payload, '$.pane') from event where type = 'WorkerLaunchFailed'").query(String.class).single())
                .isEqualTo("dialog-trust");
        assertThat(home.eventTypesOf(new TaskId("fit-horn"))).containsExactly("WorkerStarted");
    }

    @Test
    void wakesThePrimaryInTheFirstRoundWithTheDirectoryALaunchIsAskedToTrust() throws IOException {
        TestHome home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        Worker asked = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        Worker started = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-horn", "harness", "HRN-4"), CategoryId.IMPLEMENTATION);
        home.workerHooks().sessionStarted(started.id(), started.session(), null);
        home.runtime().askingToTrust("/srv/edi-work/tasks/fit-lamp");

        home.clock().advance(Duration.ofSeconds(30));
        assertThat(home.noticeMissedLaunches().notice()).extracting(Worker::id).containsExactly(asked.id());
        home.clock().advance(Duration.ofMinutes(10));
        assertThat(home.noticeMissedLaunches().notice()).isEmpty();

        assertThat(home.wakes().unacknowledged()).extracting(QueuedWake::wake)
                .containsExactly(new Wake(WakeKind.ASKED_TO_TRUST, asked.id().task(), asked.id(), "/srv/edi-work/tasks/fit-lamp", null));
        assertThat(healthOf(home, asked)).isInstanceOf(WorkerHealth.LaunchFailed.class);
    }

    @Test
    void raisesEachDirectoryALaunchIsAskedToTrustOnceAlsoAfterTheLaunchWasRecordedAsFailed() throws IOException {
        TestHome home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        Worker asked = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        home.clock().advance(Duration.ofMinutes(2));
        home.noticeMissedLaunches().notice();
        Instant failedAt = home.clock().now();

        for (String question : List.of("/srv/edi-work/copies/harness/fit-lamp", "/srv/edi-work/tasks/fit-lamp")) {
            home.runtime().askingToTrust(question);
            home.clock().advance(Duration.ofSeconds(30));
            home.noticeMissedLaunches().notice();
            home.noticeMissedLaunches().notice();
        }

        assertThat(home.wakes().unacknowledged()).extracting(queued -> queued.wake().kind(), queued -> queued.wake().detail()).containsExactly(
                tuple(WakeKind.LAUNCH_FAILED, "idle-prompt"),
                tuple(WakeKind.ASKED_TO_TRUST, "/srv/edi-work/copies/harness/fit-lamp"),
                tuple(WakeKind.ASKED_TO_TRUST, "/srv/edi-work/tasks/fit-lamp"));
        assertThat(healthOf(home, asked)).isEqualTo(new WorkerHealth.LaunchFailed(failedAt));
    }

    @Test
    void readsAWorkerWhoseTrustQuestionAPersonAnsweredAsAtItsWork() throws IOException {
        TestHome home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        Worker asked = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        home.runtime().askingToTrust("/srv/edi-work/tasks/fit-lamp");
        home.noticeMissedLaunches().notice();

        home.workerHooks().sessionStarted(asked.id(), asked.session(), null);

        assertThat(healthOf(home, asked)).isInstanceOf(WorkerHealth.Idle.class);
    }

    private static WorkerHealth healthOf(TestHome home, Worker worker) {
        return home.workerList().judged(home.workers().get(worker.id()).orElseThrow()).health();
    }
}
