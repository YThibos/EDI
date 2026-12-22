package io.github.ythibos.edi.application.fleet;

import static io.github.ythibos.edi.testing.Cards.card;
import static io.github.ythibos.edi.testing.Intakes.captainItem;
import static io.github.ythibos.edi.testing.Intakes.ship;
import static io.github.ythibos.edi.testing.Intakes.shipBlockedBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.application.task.NewTask;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.PipelineRun;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.landing.AfterTheMergedHead;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.plan.PlanDraft;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.SliceDraft;
import io.github.ythibos.edi.domain.plan.SliceWait;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.CleanupRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.MechanicalChangeAccepted;
import io.github.ythibos.edi.domain.event.DomainEvent.MechanicalChangeRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.StatusReported;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.HoldKind;
import io.github.ythibos.edi.domain.task.HoldUntil;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.StageTrigger.LandingObserved;
import io.github.ythibos.edi.domain.task.StageTrigger.RequestMerged;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.Handovers;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class FleetSnapshotQueryTest {

    private static final MergeRequestAddress REQUEST =
            new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITLAB, "forge.example.org", "team/harness"), 5);
    private static final StatusKey SOCKET = new StatusKey("socket");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void openTheHome() throws IOException {
        home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(57);
    }

    @Test
    void putsOpenWorkWhereItWaits() {
        add(ship("lantern", "Rework the lantern"));
        add(ship("horn", "Tune the horn"));
        add(ship("mast", "Paint the mast"));
        add(captainItem("lamp-choice", "Choose the lamp"));
        home.putInFlight(new TaskId("horn"));
        hold("mast", HoldUntil.day(LocalDate.of(2026, 11, 1)));
        raise("lamp-choice");

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waiting().decisions()).extracting(open -> open.decision().number(), open -> open.task().id())
                .containsExactly(tuple(new DecisionNumber(58), new TaskId("lamp-choice")));
        assertThat(fleet.ongoing()).extracting(ongoing -> ongoing.task().id()).containsExactly(new TaskId("horn"));
        assertThat(fleet.parked()).extracting(parked -> parked.task().id()).containsExactly(new TaskId("mast"));
        assertThat(fleet.queued()).extracting(Task::id).containsExactly(new TaskId("lantern"));
        assertThat(fleet.isQuiet()).isFalse();
    }

    @Test
    void gathersAPlanUnderwayIntoOneRowAndLeavesItsSlicesOutOfTheStandaloneLists() {
        home.addPlan().add(harbourPlan(), Actor.PRIMARY);
        add(ship("lantern", "Rework the lantern"));
        home.markDone(new TaskId("fit-the-lamp"));
        home.putInFlight(new TaskId("paint-the-lamp"));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.plans()).singleElement().satisfies(standings -> {
            assertThat(standings.plan().key()).isEqualTo(WorkKey.parse("HRN-40"));
            assertThat(standings.landed()).isEqualTo(1);
            assertThat(standings.workingSlices()).containsExactly(2);
            assertThat(standings.nextSlice()).hasValueSatisfying(next -> assertThat(next.task().id()).isEqualTo(new TaskId("oil-the-gate")));
        });
        assertThat(fleet.ongoing()).extracting(ongoing -> ongoing.task().id()).containsExactly(new TaskId("paint-the-lamp"));
        assertThat(fleet.ongoingOutsideThePlans()).isEmpty();
        assertThat(fleet.queuedOutsideThePlans()).extracting(Task::id).containsExactly(new TaskId("lantern"));
        assertThat(fleet.isQuiet()).isFalse();
    }

    @Test
    void showsNoPlanBeforeItsFirstSliceStarts() {
        home.addPlan().add(harbourPlan(), Actor.PRIMARY);
        home.putAt(new TaskId("fit-the-lamp"), TaskStage.DROPPED);

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.plans()).isEmpty();
        assertThat(fleet.queuedOutsideThePlans()).extracting(Task::id).containsExactlyInAnyOrder(new TaskId("paint-the-lamp"), new TaskId("oil-the-gate"));
    }

    @Test
    void showsNoPlanOnceEverySliceHasLandedOrBeenDropped() {
        home.addPlan().add(harbourPlan(), Actor.PRIMARY);
        home.markDone(new TaskId("fit-the-lamp"));
        home.putAt(new TaskId("paint-the-lamp"), TaskStage.LANDED);
        home.putAt(new TaskId("oil-the-gate"), TaskStage.DROPPED);

        assertThat(home.fleetSnapshot().snapshot().plans()).isEmpty();
    }

    @Test
    void keepsAPlanUnderwayWhileASliceThatStartedHasNotLanded() {
        home.addPlan().add(harbourPlan(), Actor.PRIMARY);
        home.putAt(new TaskId("fit-the-lamp"), TaskStage.MERGED);
        home.putAt(new TaskId("paint-the-lamp"), TaskStage.DROPPED);
        home.putAt(new TaskId("oil-the-gate"), TaskStage.DROPPED);

        assertThat(home.fleetSnapshot().snapshot().plans()).extracting(standings -> standings.plan().key()).containsExactly(WorkKey.parse("HRN-40"));
    }

    @Test
    void putsADecisionOnABlockedTaskBeforeTheCaptainAndParksTheTaskWithItsNumber() {
        add(ship("lantern", "Rework the lantern"));
        add(shipBlockedBy("lamp-fitting", "Fit the lamp", "lantern"));
        raise("lamp-fitting");

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waiting().decisions()).extracting(open -> open.decision().number()).containsExactly(new DecisionNumber(58));
        assertThat(fleet.waiting().count()).isEqualTo(1);
        assertThat(fleet.parked()).singleElement().satisfies(parked -> {
            assertThat(parked.decision().number()).isEqualTo(new DecisionNumber(58));
            assertThat(parked.blockers()).extracting(Task::id).containsExactly(new TaskId("lantern"));
            assertThat(parked.isBlocked()).isTrue();
        });
    }

    @Test
    void stopsParkingADecisionsTaskOnceItsBlockerIsDone() {
        add(ship("lantern", "Rework the lantern"));
        add(shipBlockedBy("lamp-fitting", "Fit the lamp", "lantern"));
        raise("lamp-fitting");
        home.markDone(new TaskId("lantern"));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waiting().decisions()).extracting(open -> open.task().id()).containsExactly(new TaskId("lamp-fitting"));
        assertThat(fleet.parked()).isEmpty();
    }

    @Test
    void putsABoardWithQuestionsBeforeTheCaptainUntilARoundAnswersThem() {
        add(ship("lantern", "Rework the lantern"));
        Board armed = home.boards().arm(new TaskId("lantern"), directory.resolve("board.html").toString(), BoardRounds.asking(3), TestHome.START);

        WaitingOnTheCaptain posted = home.fleetSnapshot().snapshot().waiting();
        home.boards().update(armed.answeredOnceMore());
        WaitingOnTheCaptain answered = home.fleetSnapshot().snapshot().waiting();

        assertThat(posted.boards()).singleElement().satisfies(waiting -> {
            assertThat(waiting.task().id()).isEqualTo(new TaskId("lantern"));
            assertThat(waiting.board().openQuestions()).isEqualTo(3);
            assertThat(waiting.board().link()).isEqualTo(BoardRounds.LINK);
        });
        assertThat(posted.count()).isEqualTo(1);
        assertThat(answered.isEmpty()).isTrue();
    }

    @Test
    void putsADecisionBoundToAListeningBoardUnderThatBoardEvenOnceTheBoardAsksNothingElse() {
        add(ship("lantern", "Rework the lantern"));
        add(captainItem("lamp-choice", "Choose the lamp"));
        raise("lamp-choice");
        DecisionNumber lamp = home.decisions().ofTask(new TaskId("lamp-choice")).orElseThrow().number();
        Board armed = home.boards().arm(new TaskId("lantern"), directory.resolve("board.html").toString(), BoardRounds.asking(2, lamp), TestHome.START);

        WaitingOnTheCaptain asking = home.fleetSnapshot().snapshot().waiting();
        home.boards().update(armed.answeredOnceMore());
        WaitingOnTheCaptain answeredAllButTheDecision = home.fleetSnapshot().snapshot().waiting();

        assertThat(asking.decisions()).isEmpty();
        assertThat(asking.boards()).singleElement().satisfies(waiting -> assertThat(waiting.decisions()).extracting(open -> open.decision().number())
                .containsExactly(lamp));
        assertThat(asking.count()).isEqualTo(1);
        assertThat(answeredAllButTheDecision.decisions()).isEmpty();
        assertThat(answeredAllButTheDecision.boards()).singleElement().satisfies(waiting -> {
            assertThat(waiting.board().openQuestions()).isZero();
            assertThat(waiting.decisions()).extracting(open -> open.decision().number()).containsExactly(lamp);
        });
    }

    @Test
    void putsADecisionBoundToABoardArmedWithNoOtherQuestionUnderThatBoard() {
        add(ship("lantern", "Rework the lantern"));
        add(captainItem("lamp-choice", "Choose the lamp"));
        raise("lamp-choice");
        DecisionNumber lamp = home.decisions().ofTask(new TaskId("lamp-choice")).orElseThrow().number();
        home.boards().arm(new TaskId("lantern"), directory.resolve("board.html").toString(), BoardRounds.asking(0, lamp), TestHome.START);

        WaitingOnTheCaptain waiting = home.fleetSnapshot().snapshot().waiting();

        assertThat(waiting.decisions()).isEmpty();
        assertThat(waiting.boards()).singleElement().satisfies(board -> assertThat(board.decisions()).extracting(open -> open.decision().number())
                .containsExactly(lamp));
        assertThat(waiting.count()).isEqualTo(1);
    }

    @Test
    void putsAnOpenRequestBeforeTheCaptainOnceItsDoneIsAcceptedUntilItIsMerged() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        Worker worker = WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        home.deliveries().save(Delivery.of(lamp.id(), requestIn(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));

        WaitingOnTheCaptain beforeDone = home.fleetSnapshot().snapshot().waiting();
        home.workers().update(worker.reported(new StatusReport(StatusState.DONE, null, null, "The lamp is fitted."), TestHome.START));
        Handovers.delivered(home, worker.id());
        WaitingOnTheCaptain afterDone = home.fleetSnapshot().snapshot().waiting();
        home.deliveries().save(home.deliveries().of(lamp.id()).orElseThrow().observed(requestIn(MergeRequestState.MERGED), new BaseBranch("main"), TestHome.START));
        WaitingOnTheCaptain afterTheMerge = home.fleetSnapshot().snapshot().waiting();

        assertThat(beforeDone.reviews()).isEmpty();
        assertThat(afterDone.reviews()).singleElement().satisfies(ready -> {
            assertThat(ready.task().id()).isEqualTo(lamp.id());
            assertThat(ready.delivery().address().url()).isEqualTo(REQUEST.url());
        });
        assertThat(afterTheMerge.reviews()).isEmpty();
    }

    @Test
    void holdsAHandedOverRequestAsChangingWhileItsPipelineRuns() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), new PipelineRun("01RUN", "running", "review", false, "abc123", REQUEST.url(), false), TestHome.START);

        FleetSnapshot running = observedOnTheForge(lamp);
        home.pipelineRuns().save(lamp.id(), new PipelineRun("01RUN", "completed", null, false, "abc123", REQUEST.url(), false), TestHome.START);
        FleetSnapshot finished = observedOnTheForge(lamp);

        assertThat(running.waiting().reviews()).isEmpty();
        assertThat(running.changing()).singleElement().satisfies(changing -> {
            assertThat(changing.task().id()).isEqualTo(lamp.id());
            assertThat(changing.delivery().address().url()).isEqualTo(REQUEST.url());
            assertThat(changing.whyChanging()).isEqualTo("its pipeline is still at work in its review step");
        });
        assertThat(running.waiting().count()).isZero();
        assertThat(running.ongoing()).extracting(ongoing -> ongoing.task().id()).containsExactly(lamp.id());
        assertThat(running.comingBackOf(lamp.id())).isPresent();
        assertThat(finished.changing()).isEmpty();
        assertThat(finished.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
    }

    @Test
    void putsAHandedOverRequestBeforeTheCaptainWhileItsPipelineOnlyWatchesItsPassedChecks() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), watchingTheChecks(true), TestHome.START);

        FleetSnapshot watching = observedOnTheForge(lamp);

        assertThat(watching.changing()).isEmpty();
        assertThat(watching.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
    }

    @Test
    void holdsAHandedOverRequestAsChangingWhileItsPipelineWatchesChecksThatHaveNotPassed() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), watchingTheChecks(true), TestHome.START);
        home.pipelineRuns().save(lamp.id(), watchingTheChecks(false), TestHome.START.plusSeconds(60));

        FleetSnapshot fixing = observedOnTheForge(lamp);

        assertThat(fixing.waiting().reviews()).isEmpty();
        assertThat(fixing.changing()).singleElement().satisfies(changing -> assertThat(changing.whyChanging()).isEqualTo("its checks are not green yet"));
    }

    @Test
    void putsAHandedOverRequestBeforeTheCaptainOnceItsPipelineEndedOnPassedChecks() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), new PipelineRun("01RUN", "handed_off", null, false, "2222", REQUEST.url(), true), TestHome.START);

        FleetSnapshot handedOff = observedOnTheForge(lamp);

        assertThat(handedOff.changing()).isEmpty();
        assertThat(handedOff.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
    }

    @Test
    void putsAHandedOverRequestBeforeTheCaptainWhateverItsCiStepEndedIn() {
        Task lamp = handedOverWithAnOpenRequest();
        for (PipelineRun ended : List.of(endedInItsCiStep("cancelled"), endedInItsCiStep("failed"),
                new PipelineRun("01RUN", "ci_monitor_interrupted", null, false, "2222", REQUEST.url(), false))) {
            home.pipelineRuns().save(lamp.id(), ended, TestHome.START);

            FleetSnapshot waiting = observedOnTheForge(lamp);

            assertThat(waiting.changing()).as(ended.status()).isEmpty();
            assertThat(waiting.waiting().reviews()).as(ended.status()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
        }
    }

    @Test
    void holdsAHandedOverRequestAsChangingWhileTheForgeShowsFailedChecksOnItsHead() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), endedInItsCiStep("failed"), TestHome.START);
        home.deliveries().save(home.deliveries().of(lamp.id()).orElseThrow().observed(withChecks(HeadChecks.FAILED), new BaseBranch("main"), TestHome.START));
        FleetSnapshot red = observedOnTheForge(lamp);

        home.deliveries().save(home.deliveries().of(lamp.id()).orElseThrow().observed(withChecks(HeadChecks.UNDECIDED), new BaseBranch("main"), TestHome.START));
        FleetSnapshot undecided = observedOnTheForge(lamp);

        assertThat(red.waiting().reviews()).isEmpty();
        assertThat(red.changing()).singleElement().satisfies(changing -> assertThat(changing.whyChanging()).isEqualTo("checks failing on its head"));
        assertThat(undecided.changing()).isEmpty();
        assertThat(undecided.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
    }

    @Test
    void holdsAHandedOverRequestAsChangingOnceItsPipelineFailedInAStepOfItsOwn() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), new PipelineRun("01RUN", "failed", "test", false, "2222", REQUEST.url(), false), TestHome.START);

        FleetSnapshot failed = observedOnTheForge(lamp);

        assertThat(failed.waiting().reviews()).isEmpty();
        assertThat(failed.changing()).singleElement()
                .satisfies(changing -> assertThat(changing.whyChanging()).isEqualTo("its pipeline failed in its test step"));
    }

    @Test
    void putsAHandedOverRequestBeforeTheCaptainOnceAStopOfThePipelineServiceEndedItsRun() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), new PipelineRun("01RUN", "failed", "review", true, "2222", REQUEST.url(), false), TestHome.START);

        FleetSnapshot stopped = observedOnTheForge(lamp);

        assertThat(stopped.changing()).isEmpty();
        assertThat(stopped.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
    }

    @Test
    void putsAHandedOverRequestBeforeTheCaptainOnChecksTheForgeShowsPassedAfterItsPipelineFailed() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), new PipelineRun("01RUN", "cancelled", "review", false, "2222", REQUEST.url(), false), TestHome.START);
        home.deliveries().save(home.deliveries().of(lamp.id()).orElseThrow().observed(withChecks(HeadChecks.PASSED), new BaseBranch("main"), TestHome.START));

        FleetSnapshot green = observedOnTheForge(lamp);

        assertThat(green.changing()).isEmpty();
        assertThat(green.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
    }

    @Test
    void holdsAHandedOverRequestAsChangingWhileItIsStillADraft() {
        Task lamp = handedOverWithAnOpenRequest();
        home.deliveries().save(home.deliveries().of(lamp.id()).orElseThrow().observed(stillADraft(), new BaseBranch("main"), TestHome.START));

        FleetSnapshot draft = observedOnTheForge(lamp);

        assertThat(draft.waiting().reviews()).isEmpty();
        assertThat(draft.changing()).singleElement().satisfies(changing -> assertThat(changing.whyChanging()).isEqualTo("still a draft"));
    }

    @Test
    void holdsAHandedOverRequestWhosePipelineWatchesPassedChecksAsChangingWhileASteerWaits() {
        Task lamp = handedOverWithAnOpenRequest();
        home.pipelineRuns().save(lamp.id(), watchingTheChecks(true), TestHome.START);
        home.steerWorker().steer(new TaskReference.ById(lamp.id()), "Amend the lamp's record too.", null, Actor.PRIMARY);

        FleetSnapshot steered = observedOnTheForge(lamp);

        assertThat(steered.waiting().reviews()).isEmpty();
        assertThat(steered.changing()).singleElement().satisfies(changing -> assertThat(changing.whyChanging()).isEqualTo("a steer was sent; steer 1 not acknowledged"));
    }

    @Test
    void holdsAHandedOverRequestAsChangingFromTheSteerUntilItsWorkerReportsDoneAgain() {
        Task lamp = handedOverWithAnOpenRequest();
        home.steerWorker().steer(new TaskReference.ById(lamp.id()), "Amend the lamp's record too.", null, Actor.PRIMARY);
        home.steerWorker().steer(new TaskReference.ById(lamp.id()), "And its history line.", null, Actor.PRIMARY);

        FleetSnapshot steered = observedOnTheForge(lamp);
        Worker worker = home.workers().latestOf(lamp.id()).orElseThrow();
        home.workerInbox().acknowledge(worker.id(), 1);
        home.workerInbox().acknowledge(worker.id(), 2);
        FleetSnapshot acknowledged = observedOnTheForge(lamp);
        reportDone(lamp);
        FleetSnapshot doneAgain = observedOnTheForge(lamp);

        assertThat(steered.waiting().reviews()).isEmpty();
        assertThat(steered.changing()).singleElement()
                .satisfies(changing -> assertThat(changing.whyChanging()).isEqualTo("a steer was sent; steers 1, 2 not acknowledged"));
        assertThat(acknowledged.waiting().reviews()).isEmpty();
        assertThat(acknowledged.changing()).singleElement().satisfies(changing -> assertThat(changing.whyChanging()).isEqualTo("a steer was sent"));
        assertThat(doneAgain.changing()).isEmpty();
        assertThat(doneAgain.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
    }

    @Test
    void holdsARequestAsChangingOnceItsWorkerIsBackAtWorkButNeverAFirstPassDraft() {
        Task lamp = handedOverWithAnOpenRequest();
        Task shade = WorkerFixtures.queuedShip("hang-shade", "harness", "HRN-4");
        WorkerFixtures.servingWorkerOn(home, shade, CategoryId.IMPLEMENTATION);
        home.deliveries().save(Delivery.of(shade.id(), firstPassDraft(), new BaseBranch("main"), TestHome.START));
        backAtWork(lamp);

        FleetSnapshot backAtWork = observedOnTheForge(lamp);
        reportDone(lamp);
        FleetSnapshot doneAgain = observedOnTheForge(lamp);

        assertThat(backAtWork.waiting().reviews()).isEmpty();
        assertThat(backAtWork.changing()).singleElement().satisfies(changing -> {
            assertThat(changing.task().id()).isEqualTo(lamp.id());
            assertThat(changing.whyChanging()).isEqualTo("its worker is back at work");
        });
        assertThat(doneAgain.changing()).isEmpty();
        assertThat(doneAgain.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
    }

    @Test
    void keepsARequestWhoseMechanicalDoneAwaitsItsCheckOutOfTheZone() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.MECHANICAL);
        home.deliveries().save(Delivery.of(lamp.id(), requestIn(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));
        reportDone(lamp);

        FleetSnapshot checking = home.fleetSnapshot().snapshot();

        assertThat(checking.waiting().reviews()).isEmpty();
        assertThat(checking.changing()).isEmpty();
    }

    @Test
    void remembersAnAcceptedMechanicalDoneWhileItsWorkerIsCheckedAgainAndRefused() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.MECHANICAL);
        home.deliveries().save(Delivery.of(lamp.id(), requestIn(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));
        reportDone(lamp);
        checkTheMechanicalDone(lamp, true);

        WaitingOnTheCaptain accepted = home.fleetSnapshot().snapshot().waiting();
        backAtWork(lamp);
        reportDone(lamp);
        FleetSnapshot checkedAgain = home.fleetSnapshot().snapshot();
        checkTheMechanicalDone(lamp, false);
        FleetSnapshot refused = home.fleetSnapshot().snapshot();

        assertThat(accepted.reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
        assertThat(checkedAgain.waiting().reviews()).isEmpty();
        assertThat(checkedAgain.changing()).extracting(ChangingRequest::whyChanging).containsExactly("its worker is back at work");
        assertThat(refused.waiting().reviews()).isEmpty();
        assertThat(refused.changing()).extracting(ChangingRequest::whyChanging).containsExactly("its worker is back at work");
    }

    @Test
    void listsADeliveredScoutWhoseDecisionWasAnsweredAsReportReadyAndNotAsOngoing() {
        Task survey = WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-5");
        WorkerFixtures.servingWorkerOn(home, survey, CategoryId.RESEARCH);
        raise("survey-lamps");
        reportDone(survey);

        FleetSnapshot asking = home.fleetSnapshot().snapshot();
        home.answerDecision().answer(new TaskReference.ByDecision(new DecisionNumber(58)),
                new GivenAnswer("D58 A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);
        FleetSnapshot answered = home.fleetSnapshot().snapshot();

        assertThat(asking.waiting().decisions()).extracting(open -> open.task().id()).containsExactly(survey.id());
        assertThat(asking.finishing()).isEmpty();
        assertThat(answered.ongoing()).isEmpty();
        assertThat(answered.finishing()).singleElement().satisfies(finishing -> {
            assertThat(finishing.task().id()).isEqualTo(survey.id());
            assertThat(finishing.standing()).isEqualTo(FinishingTask.Standing.REPORT_READY);
            assertThat(finishing.whatHasNotLanded()).isEmpty();
        });
    }

    @Test
    void listsNoTaskBothAsOngoingAndAsReadyForReview() {
        Task lamp = handedOverWithAnOpenRequest();
        add(ship("horn", "Tune the horn"));
        home.putInFlight(new TaskId("horn"));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(lamp.id());
        assertThat(fleet.ongoing()).extracting(ongoing -> ongoing.task().id()).containsExactly(new TaskId("horn"));
    }

    @Test
    void keepsADeliveredShipWhoseRequestIsStillADraftOngoing() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        home.deliveries().save(Delivery.of(lamp.id(), stillADraft(), new BaseBranch("main"), TestHome.START));
        reportDone(lamp);

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.finishing()).isEmpty();
        assertThat(fleet.waiting().reviews()).isEmpty();
        assertThat(fleet.ongoing()).singleElement().satisfies(ongoing -> {
            assertThat(ongoing.task().id()).isEqualTo(lamp.id());
            assertThat(fleet.whyChanging(ongoing)).contains("still a draft");
        });
    }

    @Test
    void listsADeliveredShipWithoutAnOpenRequestAsFinishingDeliveredAndNotAsOngoing() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        reportDone(lamp);

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.ongoing()).isEmpty();
        assertThat(fleet.waiting().reviews()).isEmpty();
        assertThat(fleet.finishing()).singleElement().satisfies(finishing -> {
            assertThat(finishing.task().id()).isEqualTo(lamp.id());
            assertThat(finishing.standing().word()).isEqualTo("delivered");
            assertThat(finishing.whatHasNotLanded()).isEmpty();
            assertThat(finishing.requestMergedElsewhere()).isEmpty();
        });
    }

    @Test
    void namesTheCommitsAMergeLeftUnlandedUntilARefusedCleanupNamesWhatItFound() {
        Task lamp = handedOverWithAnOpenRequest();
        BranchCommit late = new BranchCommit("b30e15a9f1c2d3e4", "Amend the lamp's record", false);
        home.inOneTransaction(() -> home.taskStages().moved(home.tasks().get(lamp.id()), new RequestMerged("2222", AfterTheMergedHead.lackedByTheBase(List.of(late))), Actor.CORE,
                TestHome.START));

        FleetSnapshot merged = home.fleetSnapshot().snapshot();
        home.events().record(new CleanupRefused(lamp.id(), List.of("commit b30e15a9f1c2 the worker's words: \"Amend the lamp's record\" is not in origin/main")), Actor.CORE,
                TestHome.START);
        FleetSnapshot refused = home.fleetSnapshot().snapshot();

        assertThat(merged.ongoing()).isEmpty();
        assertThat(merged.waiting().reviews()).isEmpty();
        assertThat(merged.finishing()).singleElement().satisfies(finishing -> {
            assertThat(finishing.standing()).isEqualTo(FinishingTask.Standing.NOT_LANDED);
            assertThat(finishing.whatHasNotLanded()).contains("1 commit not landed: commit b30e15a9f1c2 the worker's words: \"Amend the lamp's record\"");
        });
        assertThat(refused.finishing()).singleElement().satisfies(finishing -> assertThat(finishing.whatHasNotLanded())
                .contains("its cleanup found work that has not landed: commit b30e15a9f1c2 the worker's words: \"Amend the lamp's record\" is not in origin/main"));
    }

    @Test
    void keepsAMergedTaskWhoseWorkerAsksAQuestionFinishingWithItsQuestionBeforeEdi() {
        Task lamp = handedOverWithAnOpenRequest();
        home.inOneTransaction(() -> home.taskStages().moved(home.tasks().get(lamp.id()), new RequestMerged("2222", AfterTheMergedHead.NOTHING), Actor.CORE,
                TestHome.START));
        home.recordStatus().report(home.workers().latestOf(lamp.id()).orElseThrow().id(), StatusState.NEEDS_DECISION, SOCKET, null,
                "Which commit lands the record?");

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.ongoing()).isEmpty();
        assertThat(fleet.finishing()).extracting(finishing -> finishing.task().id()).containsExactly(lamp.id());
        assertThat(fleet.waiting().workerQuestions()).singleElement().satisfies(question -> {
            assertThat(question.task().id()).isEqualTo(lamp.id());
            assertThat(question.question()).isEqualTo("Which commit lands the record?");
        });
    }

    @Test
    void putsADeliveredTaskWhoseWorkerStoppedOnAnErrorBeforeEdiWithTheTimeOfTheStop() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        reportDone(lamp);
        Instant stoppedAt = home.clock().now();
        home.workerHooks().stopFailed(home.workers().latestOf(lamp.id()).orElseThrow().id(), "overloaded", null);
        home.clock().advance(Duration.ofMinutes(15));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.finishing()).extracting(finishing -> finishing.task().id()).containsExactly(lamp.id());
        assertThat(fleet.waiting().errorStopped()).extracting(stopped -> stopped.task().id(), ErrorStoppedWorker::stoppedFor)
                .containsExactly(tuple(lamp.id(), Duration.ofMinutes(15)));
        assertThat(fleet.errorStopOf(lamp.id())).contains(stoppedAt);
    }

    @Test
    void forgetsTheCommitsAMergeLeftUnlandedOnceTheTaskHasLanded() {
        Task lamp = handedOverWithAnOpenRequest();
        BranchCommit late = new BranchCommit("b30e15a9f1c2d3e4", "Amend the lamp's record", false);
        home.inOneTransaction(() -> home.taskStages().moved(home.tasks().get(lamp.id()), new RequestMerged("2222", AfterTheMergedHead.lackedByTheBase(List.of(late))), Actor.CORE,
                TestHome.START));
        home.inOneTransaction(() -> home.taskStages().moved(home.tasks().get(lamp.id()), new LandingObserved(true, List.of()), Actor.CORE,
                TestHome.START));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.finishing()).singleElement().satisfies(finishing -> {
            assertThat(finishing.standing()).isEqualTo(FinishingTask.Standing.LANDED);
            assertThat(finishing.whatHasNotLanded()).isEmpty();
        });
    }

    @Test
    void listsAMergedTaskWhoseWorkLandedAsMergedWithNothingInRed() {
        Task lamp = handedOverWithAnOpenRequest();
        home.inOneTransaction(() -> home.taskStages().moved(home.tasks().get(lamp.id()), new RequestMerged("2222", AfterTheMergedHead.NOTHING), Actor.CORE,
                TestHome.START));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.finishing()).singleElement().satisfies(finishing -> {
            assertThat(finishing.standing()).isEqualTo(FinishingTask.Standing.MERGED);
            assertThat(finishing.whatHasNotLanded()).isEmpty();
        });
    }

    @Test
    void givesAChangingTaskWithoutAnOpenRequestTheReasonItIsChanging() {
        Task survey = WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-5");
        WorkerFixtures.servingWorkerOn(home, survey, CategoryId.RESEARCH);
        reportDone(survey);
        backAtWork(survey);

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.finishing()).isEmpty();
        assertThat(fleet.ongoing()).singleElement().satisfies(ongoing -> {
            assertThat(ongoing.task().id()).isEqualTo(survey.id());
            assertThat(fleet.whyChanging(ongoing)).contains("its worker is back at work");
        });
    }

    @Test
    void marksTheDecisionRaisedForAWorkersOpenQuestionAsStoppingThatWorkerAndNoOther() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        add(captainItem("lamp-choice", "Choose the lamp"));
        ask(lamp, "Which socket does the lamp take?");
        home.clock().advance(Duration.ofMinutes(1));
        raise("fit-lamp");
        raise("lamp-choice");

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waiting().decisions()).extracting(open -> open.task().id(), OpenDecision::stopsItsWorker)
                .containsExactly(tuple(lamp.id(), true), tuple(new TaskId("lamp-choice"), false));
    }

    @Test
    void putsAWorkerQuestionBeforeEdiWithHowLongItWaitedUntilASteerThatResolvesItIsSent() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        ask(lamp, "Which socket does the lamp take?");
        home.clock().advance(Duration.ofMinutes(65));

        WaitingOnTheCaptain asked = home.fleetSnapshot().snapshot().waiting();
        home.steerWorker().steer(new TaskReference.ById(lamp.id()), "The bayonet socket.", SOCKET, Actor.PRIMARY);
        WaitingOnTheCaptain steered = home.fleetSnapshot().snapshot().waiting();
        home.workerInbox().acknowledge(home.workers().latestOf(lamp.id()).orElseThrow().id(), 1);
        WaitingOnTheCaptain acknowledged = home.fleetSnapshot().snapshot().waiting();

        assertThat(asked.workerQuestions()).singleElement().satisfies(question -> {
            assertThat(question.task().id()).isEqualTo(lamp.id());
            assertThat(question.question()).isEqualTo("Which socket does the lamp take?");
            assertThat(question.waited()).isEqualTo(Duration.ofMinutes(65));
        });
        assertThat(asked.isEmpty()).isTrue();
        assertThat(steered.workerQuestions()).isEmpty();
        assertThat(acknowledged.workerQuestions()).isEmpty();
    }

    @Test
    void keepsAnAnsweredDecisionOutOfALaterHold() {
        add(ship("lamp-fitting", "Fit the lamp"));
        raise("lamp-fitting");
        home.answerDecision().answer(new TaskReference.ByDecision(new DecisionNumber(58)),
                new GivenAnswer("D58 A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);
        hold("lamp-fitting", HoldUntil.captainsWord());

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waiting().decisions()).isEmpty();
        assertThat(fleet.parked()).singleElement().satisfies(parked -> {
            assertThat(parked.decision()).isNull();
            assertThat(parked.isBlocked()).isFalse();
        });
    }

    @Test
    void parksWorkInFlightBeforeQueuedWorkAndKeepsTheQueueOrder() {
        add(ship("lantern", "Rework the lantern"));
        add(ship("horn", "Tune the horn"));
        add(ship("mast", "Paint the mast"));
        add(ship("deck", "Scrub the deck"));
        hold("lantern", HoldUntil.captainsWord());
        home.putInFlight(new TaskId("mast"));
        hold("mast", HoldUntil.captainsWord());

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.parked()).extracting(parked -> parked.task().id()).containsExactly(new TaskId("mast"), new TaskId("lantern"));
        assertThat(fleet.ongoing()).isEmpty();
        assertThat(fleet.queued()).extracting(Task::id).containsExactly(new TaskId("horn"), new TaskId("deck"));
        assertThat(fleet.isQuiet()).isTrue();
    }

    @Test
    void carriesWhatEachOngoingTaskIsDoingTheWorkThatLandedThisWeekAndEveryAnswerUntilTheCaptainTicksIt() {
        add(ship("horn", "Tune the horn"));
        add(ship("lantern", "Rework the lantern"));
        add(ship("anchor", "Raise the anchor"));
        add(captainItem("lamp-choice", "Choose the lamp"));
        home.putInFlight(new TaskId("horn"));
        home.pipelineRuns().save(new TaskId("horn"), new PipelineRun("01RUN", "running", "review", false, "abc123", null, false), TestHome.START);
        home.markDone(new TaskId("anchor"));
        home.clock().advance(Duration.ofDays(8));
        home.markDone(new TaskId("lantern"));
        raise("lamp-choice");
        home.answerDecision().answer(new TaskReference.ByDecision(new DecisionNumber(58)),
                new GivenAnswer("A: the simple way", new OptionKey('A'), "", AnswerChannel.CONSOLE), Actor.CAPTAIN);

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.ongoing()).singleElement().satisfies(horn -> {
            assertThat(horn.runOfRecord().stepAtWork()).contains("review");
            assertThat(horn.worker()).isNull();
            assertThat(horn.delivery()).isNull();
        });
        assertThat(fleet.landed()).extracting(landed -> landed.task().id()).containsExactly(new TaskId("lantern"));
        assertThat(fleet.dealtWith().decisions()).singleElement().satisfies(answered -> {
            assertThat(answered.decision().answer().verbatim()).isEqualTo("A: the simple way");
            assertThat(answered.task().id()).isEqualTo(new TaskId("lamp-choice"));
        });

        home.clock().advance(Duration.ofDays(3));

        assertThat(home.fleetSnapshot().snapshot().dealtWith().decisions()).extracting(answered -> answered.decision().number())
                .containsExactly(new DecisionNumber(58));
    }

    private static MergeRequestView requestIn(MergeRequestState state) {
        boolean merged = state == MergeRequestState.MERGED;
        return new MergeRequestView(REQUEST, state, false, "feature/HRN-3", "main", "2222", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, merged ? "3333" : null, merged ? TestHome.START : null);
    }

    private static MergeRequestView stillADraft() {
        return new MergeRequestView(REQUEST, MergeRequestState.OPEN, true, "feature/HRN-3", "main", "2222", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null);
    }

    private static MergeRequestView withChecks(HeadChecks checks) {
        return new MergeRequestView(REQUEST, MergeRequestState.OPEN, false, "feature/HRN-3", "main", "2222", checks, Mergeability.UNDECIDED, null, null);
    }

    private static PipelineRun endedInItsCiStep(String status) {
        return new PipelineRun("01RUN", status, "ci", false, "2222", REQUEST.url(), false);
    }

    private static PipelineRun watchingTheChecks(boolean passed) {
        return new PipelineRun("01RUN", "running", "ci", false, "2222", REQUEST.url(), passed);
    }

    @Test
    void neverShowsAFinishedScoutAsAtWorkAndShowsItAsResearchDoneOnceNothingOnItsBoardIsOpen() {
        Task survey = WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-4");
        WorkerFixtures.servingWorkerOn(home, survey, CategoryId.RESEARCH);
        Board armed = home.boards().arm(survey.id(), directory.resolve("board.html").toString(), BoardRounds.asking(2), TestHome.START);
        reportDone(survey);

        FleetSnapshot asking = home.fleetSnapshot().snapshot();
        home.boards().update(armed.answeredOnceMore());
        FleetSnapshot answered = home.fleetSnapshot().snapshot();

        assertThat(asking.atWork()).isEmpty();
        assertThat(asking.researchDone()).isEmpty();
        assertThat(asking.waiting().boards()).extracting(waiting -> waiting.task().id()).containsExactly(survey.id());
        assertThat(answered.atWork()).isEmpty();
        assertThat(answered.researchDone()).extracting(scout -> scout.task().id()).containsExactly(survey.id());
        assertThat(answered.waitsOn(answered.researchDone().getFirst()).party()).isEqualTo(WaitsOn.Party.CAPTAIN);
    }

    @Test
    void keepsAScoutWithAnOpenDecisionOutOfTheResearchThatIsDone() {
        Task survey = WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-4");
        WorkerFixtures.servingWorkerOn(home, survey, CategoryId.RESEARCH);
        reportDone(survey);
        raise("survey-lamps");

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.researchDone()).isEmpty();
        assertThat(fleet.waiting().decisions()).extracting(open -> open.task().id()).containsExactly(survey.id());
    }

    @Test
    void listsWorkThatWaitsOnSomeoneOutsideWithTheNameItsHoldStoresAndSinceWhen() {
        add(ship("lantern", "Rework the lantern"));
        add(ship("mast", "Paint the mast"));
        home.holdTask().holdOnSomeoneOutside(new TaskReference.ById(new TaskId("lantern")), "the harbour board", "the permit for the new lens",
                Actor.PRIMARY);
        hold("mast", HoldUntil.captainsWord());

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waitingOnOthers()).singleElement().satisfies(parked -> {
            assertThat(parked.task().id()).isEqualTo(new TaskId("lantern"));
            assertThat(fleet.waitsOn(parked)).isEqualTo(WaitsOn.someoneOutside("the harbour board", TestHome.START));
            assertThat(parked.outsideWait().orElseThrow().why()).isEqualTo("the permit for the new lens");
        });
        assertThat(fleet.heldOnOurSide()).extracting(parked -> parked.task().id()).containsExactly(new TaskId("mast"));
    }

    @Test
    void marksInFlightWorkThatWaitsOnNobodyAsStaleOnceADayHasPassed() {
        add(ship("horn", "Tune the horn"));
        home.putInFlight(new TaskId("horn"));

        FleetSnapshot fresh = home.fleetSnapshot().snapshot();
        home.clock().advance(Duration.ofHours(24));
        FleetSnapshot aDayOn = home.fleetSnapshot().snapshot();
        home.clock().advance(Duration.ofMinutes(1));
        FleetSnapshot pastADay = home.fleetSnapshot().snapshot();

        assertThat(fresh.atWork()).isEmpty();
        assertThat(fresh.ongoingStandingStill()).singleElement().satisfies(horn -> {
            assertThat(fresh.waitsOn(horn)).isEqualTo(WaitsOn.nobody(TestHome.START));
            assertThat(fresh.isStale(fresh.waitsOn(horn))).isFalse();
        });
        assertThat(aDayOn.isStale(aDayOn.waitsOn(aDayOn.ongoingStandingStill().getFirst()))).isFalse();
        assertThat(pastADay.isStale(pastADay.waitsOn(pastADay.ongoingStandingStill().getFirst()))).isTrue();
    }

    @Test
    void putsWorkWhoseWorkerRunsAtWorkAndNeverMarksItStale() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        home.clock().advance(Duration.ofDays(3));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.atWork()).singleElement().satisfies(atWork -> {
            assertThat(fleet.waitsOn(atWork).party()).isEqualTo(WaitsOn.Party.WORKER);
            assertThat(fleet.isStale(fleet.waitsOn(atWork))).isFalse();
        });
        assertThat(fleet.ongoingStandingStill()).isEmpty();
    }

    @Test
    void putsWorkWhoseWorkerHasPausedUnderStandingStillWaitingOnNobody() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        home.recordStatus().report(home.workers().latestOf(lamp.id()).orElseThrow().id(), StatusState.PAUSED, null, home.clock().now().plus(Duration.ofHours(1)),
                "Waiting for the pipeline run.");

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.atWork()).isEmpty();
        assertThat(fleet.ongoingStandingStill()).singleElement().satisfies(paused -> {
            assertThat(paused.task().id()).isEqualTo(lamp.id());
            assertThat(fleet.waitsOn(paused).party()).isEqualTo(WaitsOn.Party.NOBODY);
        });
    }

    @Test
    void labelsAPlanStandingStillWithAWorkerWhileItsNextSliceCanStart() {
        home.addPlan().add(harbourPlan(), Actor.PRIMARY);
        home.markDone(new TaskId("fit-the-lamp"));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.plansStandingStill()).singleElement()
                .satisfies(standings -> assertThat(fleet.waitsOn(standings)).isEqualTo(WaitsOn.aWorker(TestHome.START)));
    }

    @Test
    void labelsAPlanStandingStillWithNobodyWhileNoPlaceIsFreeForItsNextSliceAndMarksItStaleAfterADay() {
        FleetSnapshot fresh = harbourPlanStandingStill(harbourPlan(1, new SliceWait.None()));
        home.clock().advance(Duration.ofHours(24).plusMinutes(1));
        FleetSnapshot pastADay = home.fleetSnapshot().snapshot();

        assertThat(fresh.plansStandingStill()).singleElement().satisfies(standings -> {
            assertThat(standings.nextSlice()).hasValueSatisfying(next -> assertThat(next.isEligible()).isTrue());
            assertThat(standings.freePlaces()).isZero();
            assertThat(fresh.waitsOn(standings).party()).isEqualTo(WaitsOn.Party.NOBODY);
            assertThat(fresh.isStale(fresh.waitsOn(standings))).isFalse();
        });
        assertThat(pastADay.isStale(pastADay.waitsOn(pastADay.plansStandingStill().getFirst()))).isTrue();
    }

    @Test
    void labelsAPlanStandingStillWithNobodyWhileItsNextSliceWaitsOnASliceNotMergedAndMarksItStaleAfterADay() {
        FleetSnapshot fresh = harbourPlanStandingStill(harbourPlan(2, null));
        home.clock().advance(Duration.ofHours(24).plusMinutes(1));
        FleetSnapshot pastADay = home.fleetSnapshot().snapshot();

        assertThat(fresh.plansStandingStill()).singleElement().satisfies(standings -> {
            assertThat(standings.nextSlice()).hasValueSatisfying(next -> assertThat(next.isEligible()).isFalse());
            assertThat(standings.freePlaces()).isPositive();
            assertThat(fresh.waitsOn(standings).party()).isEqualTo(WaitsOn.Party.NOBODY);
            assertThat(fresh.isStale(fresh.waitsOn(standings))).isFalse();
        });
        assertThat(pastADay.isStale(pastADay.waitsOn(pastADay.plansStandingStill().getFirst()))).isTrue();
    }

    @Test
    void labelsAPlanStandingStillWithTheCaptainWhileHisHoldOrAnOpenDecisionHoldsItsNextSlice() {
        harbourPlanStandingStill();
        home.clock().advance(Duration.ofHours(2));
        Instant held = home.clock().now();
        hold("oil-the-gate", HoldUntil.captainsWord());
        FleetSnapshot deferred = home.fleetSnapshot().snapshot();
        home.releaseTask().release(new TaskReference.ById(new TaskId("oil-the-gate")), Actor.PRIMARY);
        home.clock().advance(Duration.ofHours(1));
        raise("oil-the-gate");
        FleetSnapshot asked = home.fleetSnapshot().snapshot();

        assertThat(deferred.waitsOn(deferred.plansStandingStill().getFirst())).isEqualTo(WaitsOn.theCaptain(held));
        assertThat(asked.waitsOn(asked.plansStandingStill().getFirst())).isEqualTo(WaitsOn.theCaptain(held.plus(Duration.ofHours(1))));
    }

    @Test
    void labelsAPlanStandingStillWithWhomItsNextSliceWaitsOnOutside() {
        harbourPlanStandingStill();
        home.clock().advance(Duration.ofHours(2));
        home.holdTask().holdOnSomeoneOutside(new TaskReference.ById(new TaskId("oil-the-gate")), "the harbour board", "the permit for the gate",
                Actor.PRIMARY);

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waitsOn(fleet.plansStandingStill().getFirst()))
                .isEqualTo(WaitsOn.someoneOutside("the harbour board", TestHome.START.plus(Duration.ofHours(2))));
    }

    @Test
    void labelsAPlanStandingStillWithNobodyOnceNoSliceIsLeftToStart() {
        harbourPlanStandingStill();
        home.putAt(new TaskId("oil-the-gate"), TaskStage.DROPPED);

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.plansStandingStill()).singleElement().satisfies(standings -> {
            assertThat(standings.nextSlice()).isEmpty();
            assertThat(fleet.waitsOn(standings).party()).isEqualTo(WaitsOn.Party.NOBODY);
        });
    }

    @Test
    void labelsAPlanStandingStillWithTheCaptainWhileTheSliceItsNextSliceAwaitsIsReadyForHisReview() {
        assertThat(waitsOnOfAPlanWhoseFirstSliceIsReady(requestIn(MergeRequestState.OPEN))).isEqualTo(WaitsOn.theCaptain(TestHome.START));
    }

    @Test
    void labelsAPlanStandingStillWithTheCaptainWhileTheSliceItsNextSliceAwaitsIsReadyToMerge() {
        assertThat(waitsOnOfAPlanWhoseFirstSliceIsReady(withChecks(HeadChecks.PASSED))).isEqualTo(WaitsOn.theCaptain(TestHome.START));
    }

    @Test
    void labelsAPlanStandingStillWithTheCaptainWhileTheSliceItsNextSliceAwaitsHoldsAnOpenDecision() {
        home.addPlan().add(harbourPlan(), Actor.PRIMARY);
        home.putInFlight(new TaskId("fit-the-lamp"));
        raise("fit-the-lamp");
        home.clock().advance(Duration.ofDays(3));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.plansStandingStill()).singleElement().satisfies(standings -> {
            assertThat(fleet.waitsOn(standings).party()).isEqualTo(WaitsOn.Party.CAPTAIN);
            assertThat(fleet.isStale(fleet.waitsOn(standings))).isFalse();
        });
    }

    private WaitsOn waitsOnOfAPlanWhoseFirstSliceIsReady(MergeRequestView request) {
        home.addPlan().add(harbourPlan(), Actor.PRIMARY);
        home.putAt(new TaskId("fit-the-lamp"), TaskStage.READY);
        home.deliveries().save(Delivery.of(new TaskId("fit-the-lamp"), request, new BaseBranch("main"), TestHome.START));
        home.clock().advance(Duration.ofDays(3));

        FleetSnapshot fleet = home.fleetSnapshot().snapshot();

        assertThat(fleet.waiting().reviews()).extracting(ready -> ready.task().id()).containsExactly(new TaskId("fit-the-lamp"));
        assertThat(fleet.plansStandingStill()).singleElement()
                .satisfies(standings -> assertThat(fleet.isStale(fleet.waitsOn(standings))).isFalse());
        return fleet.waitsOn(fleet.plansStandingStill().getFirst());
    }

    private FleetSnapshot harbourPlanStandingStill() {
        return harbourPlanStandingStill(harbourPlan());
    }

    private FleetSnapshot harbourPlanStandingStill(PlanDraft plan) {
        home.addPlan().add(plan, Actor.PRIMARY);
        home.markDone(new TaskId("fit-the-lamp"));
        home.putInFlight(new TaskId("paint-the-lamp"));
        return home.fleetSnapshot().snapshot();
    }

    private Task handedOverWithAnOpenRequest() {
        Task lamp = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        WorkerFixtures.servingWorkerOn(home, lamp, CategoryId.IMPLEMENTATION);
        home.deliveries().save(Delivery.of(lamp.id(), requestIn(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));
        reportDone(lamp);
        return lamp;
    }

    private void reportDone(Task task) {
        StatusReport report = new StatusReport(StatusState.DONE, null, null, "Fitted the lamp.");
        Worker reported = home.workers().latestOf(task.id()).orElseThrow().reported(report, TestHome.START);
        home.workers().update(reported);
        home.events().record(new StatusReported(task.id(), reported.id(), report), Actor.worker(reported.id()), TestHome.START);
        if (reported.hadItsDoneAccepted()) {
            Handovers.delivered(home, reported.id());
        }
    }

    private void backAtWork(Task task) {
        home.recordStatus().report(home.workers().latestOf(task.id()).orElseThrow().id(), StatusState.WORKING, null, null, "Fitting the lamp.");
    }

    private FleetSnapshot observedOnTheForge(Task task) {
        Handovers.observedOnTheForge(home, task.id());
        return home.fleetSnapshot().snapshot();
    }

    private void ask(Task task, String question) {
        StatusReport report = new StatusReport(StatusState.NEEDS_DECISION, SOCKET, null, question);
        Worker reported = home.workers().latestOf(task.id()).orElseThrow().reported(report, home.clock().now());
        home.workers().update(reported);
        home.events().record(new StatusReported(task.id(), reported.id(), report), Actor.worker(reported.id()), home.clock().now());
    }

    private void checkTheMechanicalDone(Task task, boolean accepted) {
        Worker checked = home.workers().latestOf(task.id()).orElseThrow().doneChecked(accepted);
        home.workers().update(checked);
        home.events().record(accepted ? new MechanicalChangeAccepted(task.id(), checked.id())
                : new MechanicalChangeRefused(task.id(), checked.id(), "the verify command failed"), Actor.CORE, TestHome.START);
        if (accepted) {
            Handovers.delivered(home, checked.id());
        }
    }

    private static MergeRequestView firstPassDraft() {
        MergeRequestAddress draft = new MergeRequestAddress(REQUEST.repository(), 6);
        return new MergeRequestView(draft, MergeRequestState.OPEN, true, "feature/HRN-4", "main", "4444", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, null, null);
    }

    private static PlanDraft harbourPlan() {
        return harbourPlan(1, null);
    }

    private static PlanDraft harbourPlan(int capacity, SliceWait gateWaits) {
        PlanHeading heading = new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"), "docs/research/HRN-40-plan.md",
                PlanGo.named("D44"), capacity, null);
        return new PlanDraft(heading, List.of(
                new SliceDraft(1, "Fit the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-41"), "", null),
                new SliceDraft(2, "Paint the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-42"), "", null),
                new SliceDraft(3, "Oil the gate", CategoryId.MECHANICAL, WorkKey.parse("HRN-43"), "", gateWaits)));
    }

    private void add(NewTask task) {
        home.addTask().add(task, Actor.PRIMARY);
    }

    private void hold(String task, HoldUntil until) {
        home.holdTask().hold(new TaskReference.ById(new TaskId(task)), HoldKind.DEFERRAL, "later", until, Actor.PRIMARY);
    }

    private void raise(String task) {
        home.raiseDecision().raise(new TaskReference.ById(new TaskId(task)), card("Which lamp?"), Actor.PRIMARY);
    }
}
