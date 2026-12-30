package io.github.ythibos.edi.application.worker;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.SupervisionRules;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerHealth;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;

@Tag("adapter")
class WorkersAtAStandstillTest {

    @TempDir
    private Path directory;

    @Test
    void wakesThePrimaryTheMomentATurnEndsOnAnErrorAndAgainEveryTenMinutes() throws IOException {
        TestHome home = harness();
        Worker lamp = briefed(home, "fit-lamp", "HRN-3");
        home.clock().advance(Duration.ofMinutes(1));
        home.workerHooks().stopFailed(lamp.id(), "overloaded", null);
        List<Wake> atTheStop = wakesOf(home, WakeKind.STOPPED_ON_AN_ERROR);
        home.clock().advance(Duration.ofMinutes(9));
        home.raiseWorkersAtAStandstill().raise();
        List<Wake> beforeTheInterval = wakesOf(home, WakeKind.STOPPED_ON_AN_ERROR);
        home.clock().advance(Duration.ofMinutes(1));
        home.raiseWorkersAtAStandstill().raise();
        home.raiseWorkersAtAStandstill().raise();

        assertThat(atTheStop).singleElement().satisfies(wake -> {
            assertThat(wake.worker()).isEqualTo(lamp.id());
            assertThat(wake.detail()).isEqualTo("overloaded");
            assertThat(wake.moment()).isEqualTo(TestHome.START.plus(Duration.ofMinutes(1)));
        });
        assertThat(beforeTheInterval).hasSize(1);
        assertThat(wakesOf(home, WakeKind.STOPPED_ON_AN_ERROR)).hasSize(2).allSatisfy(wake -> assertThat(wake.moment()).isEqualTo(atTheStop.getFirst().moment()));
    }

    @Test
    void remindsOfANewErrorStopTenMinutesAfterItAndNotFromTheRemindersOfAnEarlierOne() throws IOException {
        TestHome home = harness();
        Worker lamp = briefed(home, "fit-lamp", "HRN-3");
        home.workerHooks().stopFailed(lamp.id(), "overloaded", null);
        home.clock().advance(SupervisionRules.QUESTION_REMINDER);
        home.raiseWorkersAtAStandstill().raise();
        home.workerHooks().promptSubmitted(lamp.id(), "Carry on.", null);
        home.clock().advance(Duration.ofMinutes(50));
        home.workerHooks().stopFailed(lamp.id(), "overloaded", null);
        home.clock().advance(Duration.ofSeconds(30));
        home.raiseWorkersAtAStandstill().raise();
        List<Wake> thirtySecondsAfterTheSecondStop = wakesOf(home, WakeKind.STOPPED_ON_AN_ERROR);
        home.clock().advance(SupervisionRules.QUESTION_REMINDER.minusSeconds(30));
        home.raiseWorkersAtAStandstill().raise();

        assertThat(thirtySecondsAfterTheSecondStop).hasSize(3);
        assertThat(wakesOf(home, WakeKind.STOPPED_ON_AN_ERROR)).hasSize(4);
    }

    @Test
    void remindsOfAnErrorStopFoundLateTenMinutesAfterItWasRaisedAndNotAtOnce() throws IOException {
        TestHome home = harness();
        Worker lamp = briefed(home, "fit-lamp", "HRN-3");
        home.runtime().transcriptEndsOn(new ErrorStop(home.clock().now(), "overloaded"));
        home.clock().advance(Duration.ofMinutes(30));
        home.noticeMissedStops().notice();
        home.raiseWorkersAtAStandstill().raise();
        List<Wake> inTheRoundThatFoundIt = wakesOf(home, WakeKind.STOPPED_ON_AN_ERROR);
        home.clock().advance(SupervisionRules.QUESTION_REMINDER.minusSeconds(1));
        home.raiseWorkersAtAStandstill().raise();
        List<Wake> aSecondBeforeTheInterval = wakesOf(home, WakeKind.STOPPED_ON_AN_ERROR);
        home.clock().advance(Duration.ofSeconds(1));
        home.raiseWorkersAtAStandstill().raise();

        assertThat(healthOf(home, lamp)).isInstanceOf(WorkerHealth.StoppedOnAnError.class);
        assertThat(inTheRoundThatFoundIt).hasSize(1);
        assertThat(aSecondBeforeTheInterval).hasSize(1);
        assertThat(wakesOf(home, WakeKind.STOPPED_ON_AN_ERROR)).hasSize(2);
    }

    @Test
    void listsAWorkerStoppedOnAnErrorAsSoAndNeverAsIdle() throws IOException {
        TestHome home = harness();
        Worker lamp = briefed(home, "fit-lamp", "HRN-3");
        home.clock().advance(Duration.ofMinutes(1));
        home.workerHooks().stopFailed(lamp.id(), "overloaded", null);
        home.clock().advance(Duration.ofMinutes(15));

        String listed = PresenterFixtures.workerListText().text(home.workerList().serving());

        assertThat(healthOf(home, lamp)).isEqualTo(new WorkerHealth.StoppedOnAnError(new ErrorStop(TestHome.START.plus(Duration.ofMinutes(1)), "overloaded")));
        assertThat(listed).contains("fit-lamp#1  stopped on an error since 2026-10-15 09:01 UTC").doesNotContain("idle");
    }

    @Test
    void raisesItNoMoreOnceTheWorkerReportsOrWorksAgainOrIsStopped() throws IOException {
        TestHome home = harness();
        Worker lamp = briefed(home, "fit-lamp", "HRN-3");
        Worker horn = briefed(home, "tune-horn", "HRN-4");
        Worker kite = briefed(home, "fly-kite", "HRN-5");
        List.of(lamp, horn, kite).forEach(worker -> home.workerHooks().stopFailed(worker.id(), "overloaded", null));
        home.recordStatus().report(lamp.id(), StatusState.WORKING, null, null, "Back at the lamp.");
        home.workerHooks().promptSubmitted(horn.id(), "Carry on.", null);
        stopRequested(home, kite);
        home.clock().advance(Duration.ofMinutes(30));
        home.raiseWorkersAtAStandstill().raise();

        assertThat(healthOf(home, lamp)).isInstanceOf(WorkerHealth.Idle.class);
        assertThat(healthOf(home, horn)).isInstanceOf(WorkerHealth.Busy.class);
        assertThat(eventTypesOf(home, lamp, horn, kite)).doesNotContain("WorkerStillStoppedOnAnError");
    }

    @Test
    void raisesAWorkerSilentSinceItsLaunchAtTheSetTimeAndNotASecondBefore() throws IOException {
        TestHome home = harness();
        Worker lamp = briefed(home, "fit-lamp", "HRN-3");
        home.clock().advance(SupervisionRules.SILENT_AFTER_LAUNCH.minusSeconds(1));
        home.raiseWorkersAtAStandstill().raise();
        List<Wake> aSecondBefore = wakesOf(home, WakeKind.SILENT_SINCE_LAUNCH);
        home.clock().advance(Duration.ofSeconds(1));
        home.raiseWorkersAtAStandstill().raise();
        home.raiseWorkersAtAStandstill().raise();
        List<Wake> atTheSetTime = wakesOf(home, WakeKind.SILENT_SINCE_LAUNCH);
        home.clock().advance(SupervisionRules.QUESTION_REMINDER);
        home.raiseWorkersAtAStandstill().raise();

        assertThat(aSecondBefore).isEmpty();
        assertThat(atTheSetTime).singleElement().satisfies(wake -> {
            assertThat(wake.worker()).isEqualTo(lamp.id());
            assertThat(wake.moment()).isEqualTo(lamp.launchedAt());
        });
        assertThat(wakesOf(home, WakeKind.SILENT_SINCE_LAUNCH)).hasSize(2);
    }

    @Test
    void leavesAWorkerThatReportedOrEndedATurnSinceItsLaunchUnraised() throws IOException {
        TestHome home = harness();
        Worker lamp = briefed(home, "fit-lamp", "HRN-3");
        Worker horn = briefed(home, "tune-horn", "HRN-4");
        home.recordStatus().report(lamp.id(), StatusState.WORKING, null, null, "Fitting the lamp.");
        home.workerHooks().stopping(horn.id());
        home.clock().advance(SupervisionRules.SILENT_AFTER_LAUNCH.multipliedBy(3));
        home.raiseWorkersAtAStandstill().raise();

        assertThat(wakesOf(home, WakeKind.SILENT_SINCE_LAUNCH)).isEmpty();
    }

    @Test
    void leavesAResumedIncarnationThatWorksOnWithoutAStatusUnraised() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        Worker lamp = WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
        home.workerHooks().sessionStarted(lamp.id(), lamp.session(), null);
        home.workerHooks().promptSubmitted(lamp.id(), "Read the brief.", null);
        home.workerHooks().stopFailed(lamp.id(), "overloaded", null);
        stopRequested(home, lamp);
        home.runtime().closeEveryWindow();
        Worker resumed = home.relaunchWorker().relaunch(new TaskReference.ById(lamp.id().task()), Actor.PRIMARY).worker();
        home.workerHooks().sessionStarted(resumed.id(), resumed.session(), null);
        home.workerHooks().promptSubmitted(resumed.id(), "Run edi inbox first, then carry on with the task.", null);
        home.clock().advance(SupervisionRules.SILENT_AFTER_LAUNCH.multipliedBy(2));
        home.raiseWorkersAtAStandstill().raise();

        assertThat(resumed.launch().kind()).isEqualTo(LaunchKind.RESUME);
        assertThat(healthOf(home, resumed)).isInstanceOf(WorkerHealth.Busy.class);
        assertThat(wakesOf(home, WakeKind.SILENT_SINCE_LAUNCH)).isEmpty();
        assertThat(home.eventTypesOf(lamp.id().task())).doesNotContain("WorkerSilentSinceLaunch");
    }

    @Test
    void forgetsTheErrorStopOfAWorkerOnceItIsRelaunched() throws IOException {
        TestHome home = WorkerFixtures.homeWithProjects(directory);
        Worker lamp = WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
        home.workerHooks().sessionStarted(lamp.id(), lamp.session(), null);
        home.workerHooks().promptSubmitted(lamp.id(), "Read the brief.", null);
        home.workerHooks().stopFailed(lamp.id(), "overloaded", null);
        stopRequested(home, lamp);
        home.runtime().closeEveryWindow();
        home.relaunchWorker().relaunch(new TaskReference.ById(lamp.id().task()), Actor.PRIMARY);
        home.clock().advance(Duration.ofMinutes(30));
        home.raiseWorkersAtAStandstill().raise();

        assertThat(PresenterFixtures.workerListText().text(home.workerList().serving())).contains("fit-lamp#2").doesNotContain("error");
        assertThat(home.eventTypesOf(lamp.id().task())).doesNotContain("WorkerStillStoppedOnAnError");
    }

    private TestHome harness() throws IOException {
        return TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
    }

    private static Worker briefed(TestHome home, String task, String key) {
        Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip(task, "harness", key), CategoryId.IMPLEMENTATION);
        home.workerHooks().sessionStarted(worker.id(), worker.session(), null);
        home.workerHooks().promptSubmitted(worker.id(), "Read the brief for " + task + ".", null);
        return worker;
    }

    private static void stopRequested(TestHome home, Worker worker) {
        home.workers().update(home.workers().get(worker.id()).orElseThrow().stopRequested(home.clock().now()));
    }

    private static List<Wake> wakesOf(TestHome home, WakeKind kind) {
        return home.wakes().unacknowledged().stream().map(queued -> queued.wake()).filter(wake -> wake.kind() == kind).toList();
    }

    private static WorkerHealth healthOf(TestHome home, Worker worker) {
        return home.workerList().judged(home.workers().get(worker.id()).orElseThrow()).health();
    }

    private static List<String> eventTypesOf(TestHome home, Worker... workers) {
        return Arrays.stream(workers).flatMap(worker -> home.eventTypesOf(worker.id().task()).stream()).toList();
    }
}
