package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.pipeline.PipelineStatusFixtures;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.WaitingOnTheCaptain;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.PipelineStep;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ObservePipelinesTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void recordsARunWhenItIsFirstSeenAndWhenItEnds() {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "review", false, "1111", null, false));

        home.observePipelines().observe();
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "test", false, "1111", null, false));
        home.observePipelines().observe();
        home.observePipelines().observe();
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "completed", null, false, "1111", "https://github.com/example-owner/harness/pull/1", false));
        home.observePipelines().observe();

        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("PipelineRunSeen", "PipelineRunFinished").containsOnlyOnce("PipelineRunSeen");
        assertThat(home.pipelineRuns().latestOf(LAMP)).map(PipelineRun::status).contains("completed");
    }

    @Test
    void recordsTheMergeRequestOnceARunChangesAfterItWasOpened() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "review", false, "1111", null, false));
        home.observePipelines().observe();
        assertThat(home.deliveries().of(LAMP)).isEmpty();

        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "ci", false, "1111", draft.address().url(), false));
        home.observePipelines().observe();
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "completed", null, false, "1111", draft.address().url(), false));
        home.observePipelines().observe();

        assertThat(home.deliveries().of(LAMP)).map(Delivery::address).contains(draft.address());
        assertThat(home.eventTypesOf(LAMP)).containsOnlyOnce("DraftRecorded");
    }

    @Test
    void refusesTheDoneWhileItsPipelineRunsAndReadiesTheRequestOnceTheRunHasFinished() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.forge().marksReady(draft.address());
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "ci", false, "1111", draft.address().url(), false));
        home.observePipelines().observe();

        assertThatThrownBy(() -> done(dispatched)).isInstanceOf(Refusal.class).hasMessageContaining("its pipeline run is still running");
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "completed", null, false, "1111", draft.address().url(), false));
        home.observePipelines().observe();
        Worker handedOver = done(dispatched);
        FleetSnapshot finished = home.fleetSnapshot().snapshot();

        assertThat(handedOver.hadItsDoneAccepted()).isTrue();
        assertThat(home.pipelineRuns().latestOf(LAMP)).map(PipelineRun::status).contains("completed");
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.READY);
        assertThat(finished.changing()).isEmpty();
        assertThat(finished.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
    }

    @Test
    void recordsARunStartedAfterTheDone() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "completed", null, false, "1111", draft.address().url(), true));
        home.observePipelines().observe();
        home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "Delivered.");

        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("02RUN", "running", "review", false, "2222", draft.address().url(), false));
        home.observePipelines().observe();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(home.fleetSnapshot().snapshot().changing()).extracting(ChangingRequest::whyChanging)
                .containsExactly("a pipeline run started; still a draft; its pipeline is still at work in its review step; steer 1 not acknowledged");
        assertThat(home.pipelineRuns().latestOf(LAMP)).map(PipelineRun::id).contains("02RUN");
        assertThat(home.eventTypesOf(LAMP).stream().filter("PipelineRunSeen"::equals)).hasSize(2);
    }

    @Test
    void seesAFinishedRequestReadyWhileItsPipelineWatchesItsPassedChecksThroughEveryReArmUntilAFixStarts() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.forge().marksReady(draft.address());
        PipelineRun watching = new PipelineRun("01RUN", "running", "ci", false, "1111", draft.address().url(), false);
        home.pipeline().runs(dispatched.launched().branch(), watching);
        home.observePipelines().observe();

        assertThatThrownBy(() -> done(dispatched)).isInstanceOf(Refusal.class).hasMessageContaining("its pipeline run is still running");
        home.pipeline().runs(dispatched.launched().branch(), watching.withChecksPassed(true));
        home.observePipelines().observe();
        done(dispatched);
        FleetSnapshot passed = home.fleetSnapshot().snapshot();
        home.clock().advance(Duration.ofHours(1));
        home.observePipelines().observe();
        FleetSnapshot reArmed = home.fleetSnapshot().snapshot();
        home.pipeline().runs(dispatched.launched().branch(), watching);
        home.observePipelines().observe();
        FleetSnapshot fixing = home.fleetSnapshot().snapshot();

        assertThat(passed.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
        assertThat(passed.changing()).isEmpty();
        assertThat(reArmed.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
        assertThat(reArmed.changing()).isEmpty();
        assertThat(fixing.waiting().reviews()).isEmpty();
        assertThat(fixing.changing()).extracting(ChangingRequest::whyChanging).containsExactly("its checks are not green yet");
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.DELIVERED);
    }

    @Test
    void keepsAHandedOverRequestWhosePipelineFailedInAStepOfItsOwnChangingUntilAGreenRunIsDelivered() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.forge().marksReady(draft.address());
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "failed", "test", false, "1111", draft.address().url(), false));
        home.observePipelines().observe();
        home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "Delivered.");
        FleetSnapshot failed = home.fleetSnapshot().snapshot();

        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("02RUN", "running", "ci", false, "1111", draft.address().url(), true));
        home.observePipelines().observe();
        FleetSnapshot reRun = home.fleetSnapshot().snapshot();
        home.workerInbox().acknowledge(dispatched.launched().worker().id(), 1);
        done(dispatched);
        FleetSnapshot deliveredAgain = home.fleetSnapshot().snapshot();

        assertThat(failed.changing()).extracting(ChangingRequest::whyChanging).containsExactly("its pipeline failed in its test step");
        assertThat(reRun.changing()).extracting(ChangingRequest::whyChanging).containsExactly("a pipeline run started; steer 1 not acknowledged");
        assertThat(reRun.waiting().reviews()).isEmpty();
        assertThat(deliveredAgain.changing()).isEmpty();
        assertThat(deliveredAgain.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
    }

    @Test
    void putsAHandedOverRequestBeforeTheCaptainOnceItsWaitForCiIsCancelled() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.forge().marksReady(draft.address());
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "ci", false, "1111", draft.address().url(), false));
        home.observePipelines().observe();

        assertThatThrownBy(() -> done(dispatched)).isInstanceOf(Refusal.class).hasMessageContaining("its pipeline run is still running");
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "cancelled", "ci", false, "1111", draft.address().url(), false));
        home.observePipelines().observe();
        done(dispatched);
        FleetSnapshot cancelled = home.fleetSnapshot().snapshot();

        assertThat(cancelled.changing()).isEmpty();
        assertThat(cancelled.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
    }

    @Test
    void putsAHandedOverRequestBeforeTheCaptainOnceTheForgeShowsItsChecksPassedAfterItsPipelineFailed() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.forge().marksReady(draft.address());
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "failed", "review", false, "1111", draft.address().url(), false));
        home.observePipelines().observe();
        home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "Delivered.");
        FleetSnapshot failed = home.fleetSnapshot().snapshot();

        home.forge().showsTheChecksOf(draft.address(), HeadChecks.PASSED);
        home.followMerges().watchTheOpenDrafts();
        FleetSnapshot green = home.fleetSnapshot().snapshot();

        assertThat(failed.changing()).extracting(ChangingRequest::whyChanging).containsExactly("its pipeline failed in its review step");
        assertThat(green.changing()).isEmpty();
        assertThat(green.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
    }

    @Test
    void holdsAHandedOverRequestWhoseChecksTurnedRedAfterItsDoneOnceItsWatchGaveUp() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.forge().marksReady(draft.address());
        home.forge().showsTheChecksOf(draft.address(), HeadChecks.PASSED);
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "ci", false, "1111", draft.address().url(), true));
        home.observePipelines().observe();
        home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "Delivered.");
        WaitingOnTheCaptain green = home.fleetSnapshot().snapshot().waiting();

        home.forge().showsTheChecksOf(draft.address(), HeadChecks.FAILED);
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "failed", "ci", false, "1111", draft.address().url(), false));
        home.observePipelines().observe();
        home.followMerges().watchTheOpenDrafts();
        FleetSnapshot red = home.fleetSnapshot().snapshot();

        assertThat(green.reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
        assertThat(red.waiting().reviews()).isEmpty();
        assertThat(red.changing()).extracting(ChangingRequest::whyChanging).containsExactly("checks failing on its head");
    }

    @Test
    void putsTheRequestOfAProjectWithoutCiBeforeTheCaptainOnceItsRunPassedItsLocalSteps() throws IOException {
        WorkerFixtures.harnessWithoutCi(home);
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.forge().marksReady(draft.address());
        home.pipeline().runs(dispatched.launched().branch(),
                PipelineStatusFixtures.runIn("status-with-a-run-that-skipped-ci.toon", dispatched.launched().branch()));
        home.observePipelines().observe();
        home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "Delivered.");

        FleetSnapshot passed = home.fleetSnapshot().snapshot();

        assertThat(home.registry().entryOf(new ProjectName("harness")).skippedPipelineSteps()).contains(PipelineStep.CI);
        assertThat(home.pipelineRuns().latestOf(LAMP)).map(PipelineRun::status).contains("completed");
        assertThat(home.pipelineRuns().latestOf(LAMP).map(PipelineRun::step)).as("the step a run stopped in, never its skipped ci").isEmpty();
        assertThat(passed.changing()).isEmpty();
        assertThat(passed.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(LAMP);
    }

    @Test
    void keepsAnIdleWorkerWhosePipelineRunsFromBeingStale() {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        Worker worker = dispatched.launched().worker();
        home.workerHooks().sessionStarted(worker.id(), worker.session(), null);
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "ci", false, "1111", null, false));
        home.observePipelines().observe();

        home.clock().advance(Duration.ofMinutes(40));
        home.judgeWorkers().judge();
        assertThat(home.eventTypesOf(LAMP)).doesNotContain("WorkerStale");

        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "failed", null, false, "1111", null, false));
        home.observePipelines().observe();
        home.judgeWorkers().judge();
        assertThat(home.eventTypesOf(LAMP)).contains("WorkerStale");
    }

    @Test
    void watchesNoPipelineOfWorkThatNeverRunsOne() {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3", DeliveryMode.LOCAL_BRANCH));
        home.pipeline().runs(dispatched.launched().branch(), new PipelineRun("01RUN", "running", "review", false, "1111", null, false));

        home.observePipelines().observe();

        assertThat(home.pipelineRuns().latestOf(LAMP)).isEmpty();
    }

    private Worker done(DispatchOutcome dispatched) {
        return home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "Delivered.");
    }
}
