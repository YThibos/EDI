package io.github.ythibos.edi.web.console;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.application.fleet.DealtWith;
import io.github.ythibos.edi.application.fleet.ErrorStoppedWorker;
import io.github.ythibos.edi.application.fleet.FinishingTask;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.LandedTask;
import io.github.ythibos.edi.application.fleet.OngoingTask;
import io.github.ythibos.edi.application.fleet.OpenDecision;
import io.github.ythibos.edi.application.fleet.ParkedTask;
import io.github.ythibos.edi.application.fleet.ReadyForReview;
import io.github.ythibos.edi.application.fleet.TaskLinks;
import io.github.ythibos.edi.application.fleet.WaitingBoard;
import io.github.ythibos.edi.application.fleet.WaitingOnTheCaptain;
import io.github.ythibos.edi.application.fleet.WorkerQuestion;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.board.BoardId;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.PipelineRun;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.plan.SliceStanding;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.Holds;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.Wait;
import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.domain.worker.WorkerWindow;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.PlanFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep.SpeechShown;
import tools.jackson.databind.json.JsonMapper;

class SitrepConsolePresenterTest {

    private static final Instant NOW = PresenterFixtures.AT.plusSeconds(3_600);
    private static final MergeRequestAddress DRAFT = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 12);

    private static final WaitingOnTheCaptain NOTHING_WAITING = new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

    private final SitrepConsolePresenter presenter = PresenterFixtures.sitrepConsolePresenter();

    @Test
    void presentsEachDecisionWithItsOptionsAndRecommendationAndEachAnsweredOneUntilItIsTicked() {
        DealtWith answered = new DealtWith(List.of(new DealtWith.Answered(PresenterFixtures.answeredDecision(), PresenterFixtures.captainItem())), List.of(),
                List.of());
        ConsoleSitrep sitrep = presented(snapshot(theLampDecision(), answered, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.schema()).isEqualTo("edi-sitrep.v1");
        assertThat(sitrep.address()).isEqualTo("Commander");
        assertThat(sitrep.machine()).isEqualTo("laptop");
        assertThat(sitrep.decisions()).singleElement().satisfies(card -> {
            assertThat(card.number()).isEqualTo("D58");
            assertThat(card.task()).isEqualTo("lamp-choice");
            assertThat(card.title()).isEqualTo("Which lamp?");
            assertThat(card.options()).extracting(ConsoleSitrep.Option::key, ConsoleSitrep.Option::text)
                    .containsExactly(tuple("A", "The simple way"), tuple("B", "The thorough way"));
            assertThat(card.recommended()).isEqualTo(new ConsoleSitrep.Recommendation("A", "it is enough"));
            assertThat(card.stops()).isNull();
        });
        assertThat(sitrep.dealtWith().decisions()).singleElement().satisfies(answer -> {
            assertThat(answer.call()).isEqualTo("D58");
            assertThat(answer.verbatim()).isEqualTo("D58, A\nand keep the old one");
            assertThat(answer.option()).isEqualTo("A");
            assertThat(answer.channel()).isEqualTo("chat");
        });
    }

    @Test
    void tellsWhatEachOngoingTaskIsDoingFromItsWorkerAndItsPipeline() {
        Task horn = ship("horn", "Tune the horn");
        Task bell = ship("bell", "Polish the bell");
        Task mast = ship("mast", "Paint the mast");
        Worker reporting = workerOn(horn).reported(new StatusReport(StatusState.WORKING, null, null, "Fitting the brass."), NOW);
        PipelineRun reviewing = new PipelineRun("01RUN", "running", "review", false, "abc123", null, false);

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(
                new OngoingTask(horn, reporting, null, delivery(horn), null),
                new OngoingTask(bell, workerOn(bell), reviewing, null, null),
                new OngoingTask(mast, null, null, null, null)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.atWork()).extracting(ConsoleSitrep.Ongoing::task, ConsoleSitrep.Ongoing::state, ConsoleSitrep.Ongoing::doing,
                ConsoleSitrep.Ongoing::draft).containsExactly(
                        tuple("horn", "working", "Fitting the brass.", DRAFT.url()),
                        tuple("bell", "starting", "pipeline review", null));
        assertThat(sitrep.standingStill()).extracting(ConsoleSitrep.StandingStill::task, ConsoleSitrep.StandingStill::state,
                ConsoleSitrep.StandingStill::doing).containsExactly(tuple("mast", "waiting", "no worker yet"));
    }

    @Test
    void labelsAWorkersQuestionOrBlockAsEdisAndShowsItSettledOnceTheSteerIsAcknowledged() {
        Task horn = ship("horn", "Tune the horn");
        Task bell = ship("bell", "Polish the bell");
        Task mast = ship("mast", "Paint the mast");
        StatusKey reviewGate = new StatusKey("nm-01RUN-review");
        Worker gated = workerOn(horn).reported(new StatusReport(StatusState.NEEDS_DECISION, reviewGate, null, "Fix the review finding or skip it?"), NOW);
        Worker blocked = workerOn(bell).reported(new StatusReport(StatusState.BLOCKED, new StatusKey("polish"), null, "The polish is gone."), NOW);
        Worker settled = workerOn(mast).reported(new StatusReport(StatusState.NEEDS_DECISION, reviewGate, null, "Fix or skip?"), NOW)
                .settledBy(InboxMessage.sent(mast.id(), 1, "Fix it.", reviewGate, NOW), NOW);

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(
                new OngoingTask(horn, gated, null, null, null),
                new OngoingTask(bell, blocked, null, null, null),
                new OngoingTask(mast, settled, null, null, null)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.atWork()).extracting(ConsoleSitrep.Ongoing::task, ConsoleSitrep.Ongoing::state, ConsoleSitrep.Ongoing::doing).containsExactly(
                tuple("horn", "with me", "I am settling a question"),
                tuple("bell", "with me", "I am helping it past a block"),
                tuple("mast", "working", "back at work; I settled its question"));
    }

    @Test
    void leadsEachOngoingTaskWithItsWorkKeyOnceAndWithNothingForAnUnkeyedTask() {
        Task horn = keyed(ship("horn", "Tune the horn"), "EDI-31");
        Task bell = keyed(ship("bell", "DOCK-58: rejected request keeps its reason"), "DOCK-58");
        Task buoy = keyed(ship("buoy", "EDI-310 Paint the buoy"), "EDI-31");
        Task mast = ship("mast", "Paint the mast");

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(
                new OngoingTask(horn, null, null, null, null),
                new OngoingTask(bell, null, null, null, null),
                new OngoingTask(buoy, null, null, null, null),
                new OngoingTask(mast, null, null, null, null)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.standingStill()).extracting(ConsoleSitrep.StandingStill::key, ConsoleSitrep.StandingStill::title).containsExactly(
                tuple("EDI-31", "Tune the horn"),
                tuple("DOCK-58", "rejected request keeps its reason"),
                tuple("EDI-31", "EDI-310 Paint the buoy"),
                tuple(null, "Paint the mast"));
    }

    @Test
    void presentsTheBoardsAndTheRequestsThatWaitOnTheCaptain() {
        Task research = ship("lamp-research", "Research the lamp");
        Task lamp = ship("fit-lamp", "Fit the lamp");
        Board board = new Board(new BoardId(3), research.id(), "/tmp/board.html", BoardRounds.LINK, List.of(), 0, 2, NOW, null, null);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(new WaitingBoard(board, research, List.of())),
                List.of(new ReadyForReview(lamp, delivery(lamp), 0)), List.of(), List.of(), List.of(), List.of(), List.of());

        ConsoleSitrep sitrep = presented(snapshot(waiting, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.boards()).containsExactly(new ConsoleSitrep.Board("board:3", "lamp-research", "Research the lamp", List.of("harness"), 2,
                BoardRounds.LINK, List.of()));
        assertThat(sitrep.reviews()).containsExactly(new ConsoleSitrep.Review("fit-lamp", "Fit the lamp", List.of("harness"), DRAFT.url(), null,
                new ConsoleSitrep.AfterLanding(List.of(), null), null));
    }

    @Test
    void namesTheWorkADecisionStopsWhenItsWorkerWaitsForIt() {
        Task horn = keyed(ship("horn", "EDI-31 Tune the horn"), "EDI-31");
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(new OpenDecision(PresenterFixtures.openDecision(), horn, true)), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        ConsoleSitrep sitrep = presented(snapshot(waiting, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.decisions()).extracting(ConsoleSitrep.Card::stops).containsExactly("EDI-31 Tune the horn");
    }

    @Test
    void carriesTheStepsAfterLandingAndTheMergeOrderFromEachReviewsDeliveryNote() {
        Task lamp = ship("fit-lamp", "Fit the lamp");
        Task bell = ship("bell", "Polish the bell");
        Delivery merged = new Delivery(bell.id(), DRAFT, false, "abc123", HeadChecks.PASSED, Mergeability.UNDECIDED, MergeRequestState.MERGED, "def456", null, null, NOW, NOW, null, false);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(new ReadyForReview(lamp, delivery(lamp), 0)), List.of(), List.of(), List.of(), List.of(), List.of());
        DealtWith settled = new DealtWith(List.of(), List.of(), List.of(new DealtWith.SettledRequest(bell, merged)));
        DeliveryNote note = new DeliveryNote(List.of(WrittenStep.unmarked("Run edi up.")), List.of(), "Merges after #329.", true, List.of(), List.of(), null);
        List<TaskId> asked = new ArrayList<>();

        ConsoleSitrep sitrep = presenter.present(snapshot(waiting, settled, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()), NOW,
                ManualClock.UTC, "laptop", CaptainAddress.DEFAULT, Presence.presentSince(NOW), SpeechState.off(NOW), _ -> Map.of(), tasks -> {
                    asked.addAll(tasks);
                    return Map.of(lamp.id(), note);
                });

        assertThat(asked).containsExactly(lamp.id(), bell.id());
        assertThat(sitrep.reviews()).extracting(ConsoleSitrep.Review::afterLanding)
                .containsExactly(new ConsoleSitrep.AfterLanding(List.of("Run edi up."), "Merges after #329."));
        assertThat(sitrep.dealtWith().reviews()).containsExactly(new ConsoleSitrep.SettledReview("review:bell", "bell", "Polish the bell",
                List.of("harness"), DRAFT.url(), "merged", new ConsoleSitrep.AfterLanding(List.of(), null)));
    }

    @Test
    void listsAListeningBoardWithItsRoundAnsweredAndAnEndedBoardUnderTheirCallsUntilTheyAreTicked() {
        Task research = ship("lamp-research", "Research the lamp");
        Board listening = new Board(new BoardId(2), research.id(), "/tmp/listening.html", BoardRounds.LINK, List.of(), 1, 0, NOW, null, null);
        Board ended = new Board(new BoardId(3), research.id(), "/tmp/board.html", BoardRounds.LINK, List.of(), 1, 0, NOW, NOW, null);

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, new DealtWith(List.of(),
                List.of(new DealtWith.SettledBoard(listening, research), new DealtWith.SettledBoard(ended, research)), List.of()), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.dealtWith().boards()).containsExactly(
                new ConsoleSitrep.SettledBoard("board:2", "lamp-research", "Research the lamp", List.of("harness"), BoardRounds.LINK, "round answered"),
                new ConsoleSitrep.SettledBoard("board:3", "lamp-research", "Research the lamp", List.of("harness"), BoardRounds.LINK, "the board ended"));
    }

    @Test
    void marksARequestStillChangingAsOngoingAndComingBackWithWhyInsteadOfAsReady() {
        Task lamp = ship("fit-lamp", "Fit the lamp");
        Task horn = ship("horn", "Tune the horn");
        PipelineRun running = new PipelineRun("01RUN", "running", null, false, "abc123", DRAFT.url(), false);
        ChangingRequest changing = new ChangingRequest(lamp, delivery(lamp), "a steer was sent", running, List.of(2));

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(
                new OngoingTask(lamp, doneOn(lamp), running, delivery(lamp), null), new OngoingTask(horn, doneOn(horn), null, null, null)),
                List.of(changing), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.reviews()).isEmpty();
        assertThat(sitrep.atWork()).extracting(ConsoleSitrep.Ongoing::task, ConsoleSitrep.Ongoing::state, ConsoleSitrep.Ongoing::comingBack)
                .containsExactly(tuple("fit-lamp", "changing", "a steer was sent; still a draft; its pipeline is still at work; steer 2 not acknowledged"));
        assertThat(sitrep.standingStill()).extracting(ConsoleSitrep.StandingStill::task, ConsoleSitrep.StandingStill::state)
                .containsExactly(tuple("horn", "done"));
    }

    @Test
    void saysTheFleetStandsStillOnTheUsageLimitUntilItsFirstResetAndOnlyWhileAWorkerIsParkedOnIt() {
        Task horn = ship("horn", "Tune the horn");
        Task bell = ship("bell", "Polish the bell");
        Instant firstReset = NOW.plus(Duration.ofHours(1));
        Worker parked = workerOn(horn).promptSubmitted(NOW).parkedOn(new UsageLimit("session limit", firstReset), NOW);
        Worker alsoParked = workerOn(bell).promptSubmitted(NOW).parkedOn(new UsageLimit("session limit", firstReset.plus(Duration.ofHours(1))), NOW);

        ConsoleSitrep stopped = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(new OngoingTask(horn, parked, null, null, null),
                new OngoingTask(bell, alsoParked, null, null, null)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));
        ConsoleSitrep resumed = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(new OngoingTask(horn,
                parked.promptSubmitted(firstReset), null, null, null)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(stopped.usageLimit()).isEqualTo(new ConsoleSitrep.LimitStop(firstReset, List.of("horn", "bell")));
        assertThat(stopped.atWork()).isEmpty();
        assertThat(stopped.standingStill()).extracting(ConsoleSitrep.StandingStill::state, ConsoleSitrep.StandingStill::doing,
                ConsoleSitrep.StandingStill::limitResetsAt)
                .containsExactly(tuple("usage limit", "stopped on the session limit", firstReset),
                        tuple("usage limit", "stopped on the session limit", firstReset.plus(Duration.ofHours(1))));
        assertThat(resumed.usageLimit()).isNull();
        assertThat(resumed.atWork()).extracting(ConsoleSitrep.Ongoing::state, ConsoleSitrep.Ongoing::limitResetsAt).containsExactly(tuple("busy", null));
    }

    @Test
    void presentsAWorkerStoppedOnAnErrorAsAnErrorSinceItsStopAndNeverAsIdle() {
        Task horn = ship("horn", "Tune the horn");
        Instant stoppedAt = NOW.minus(Duration.ofMinutes(15));
        Worker stopped = stoppedOnAnError(horn, stoppedAt);

        ConsoleSitrep sitrep = presented(snapshot(stoppedOnAnErrorAt(stoppedAt, horn), DealtWith.NOTHING, List.of(new OngoingTask(horn, stopped, null, null, null)),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.atWork()).isEmpty();
        assertThat(sitrep.standingStill()).extracting(ConsoleSitrep.StandingStill::state, ConsoleSitrep.StandingStill::doing,
                ConsoleSitrep.StandingStill::stoppedOnAnErrorAt).containsExactly(tuple("error", "stopped on an error", stoppedAt));
    }

    @Test
    void putsAnErrorStopBeforeARunningPipelineAndGivesItsTimeBesideAStackedRequestsNote() {
        Task horn = ship("horn", "Tune the horn");
        Task bell = ship("bell", "Polish the bell");
        Instant stoppedAt = NOW.minus(Duration.ofMinutes(15));
        PipelineRun reviewing = new PipelineRun("01RUN", "running", "review", false, "abc123", null, false);
        Delivery stacked = new Delivery(bell.id(), DRAFT, true, "abc123", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, MergeRequestState.OPEN, null,
                "feature/EDI-7", null, NOW, NOW, null, false);

        ConsoleSitrep sitrep = presented(snapshot(stoppedOnAnErrorAt(stoppedAt, horn, bell), DealtWith.NOTHING, List.of(
                new OngoingTask(horn, stoppedOnAnError(horn, stoppedAt), reviewing, null, null),
                new OngoingTask(bell, stoppedOnAnError(bell, stoppedAt), null, stacked, null)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.atWork()).extracting(ConsoleSitrep.Ongoing::task, ConsoleSitrep.Ongoing::doing, ConsoleSitrep.Ongoing::stoppedOnAnErrorAt)
                .containsExactly(tuple("horn", "stopped on an error", stoppedAt));
        assertThat(sitrep.standingStill()).extracting(ConsoleSitrep.StandingStill::task, ConsoleSitrep.StandingStill::doing,
                ConsoleSitrep.StandingStill::stoppedOnAnErrorAt)
                .containsExactly(tuple("bell", "stopped on an error - targets feature/EDI-7, not the base: merging it does not land the work", stoppedAt));
    }

    @Test
    void givesAFinishingTaskAndARequestReadyForReviewWhoseWorkerStoppedOnAnErrorTheTimeOfItsStop() {
        Task horn = at(ship("horn", "Tune the horn"), TaskStage.DELIVERED);
        Task bell = at(ship("bell", "Polish the bell"), TaskStage.DELIVERED);
        Task lamp = at(ship("fit-lamp", "Fit the lamp"), TaskStage.READY);
        Instant stoppedAt = NOW.minus(Duration.ofMinutes(15));
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(new ReadyForReview(lamp, delivery(lamp), 0)), List.of(), List.of(),
                List.of(), List.of(), stoppedOnAnErrorAt(stoppedAt, horn, lamp).errorStopped());

        ConsoleSitrep sitrep = presented(snapshot(waiting, DealtWith.NOTHING, List.of(), List.of(),
                List.of(new FinishingTask(horn, null, List.of(), List.of()), new FinishingTask(bell, null, List.of(), List.of())), List.of(), List.of(),
                List.of(), List.of()));

        assertThat(sitrep.standingStill()).extracting(ConsoleSitrep.StandingStill::task, ConsoleSitrep.StandingStill::stoppedOnAnErrorAt)
                .containsExactly(tuple("horn", stoppedAt), tuple("bell", null));
        assertThat(sitrep.reviews()).extracting(ConsoleSitrep.Review::task, ConsoleSitrep.Review::stoppedOnAnErrorAt)
                .containsExactly(tuple("fit-lamp", stoppedAt));
    }

    @Test
    void presentsAWorkersOpenQuestionInTheZoneWithWhenItWasAsked() {
        Task horn = ship("horn", "Tune the horn");
        Instant asked = NOW.minus(Duration.ofMinutes(20));
        Worker gated = workerOn(horn).reported(new StatusReport(StatusState.NEEDS_DECISION, new StatusKey("pitch"), null, "Which pitch?"), asked);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(),
                List.of(new WorkerQuestion(horn, gated, Duration.ofMinutes(20))), List.of(), List.of(), List.of(), List.of());

        ConsoleSitrep sitrep = presented(snapshot(waiting, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(sitrep.workerQuestions()).containsExactly(new ConsoleSitrep.Question("horn", "Tune the horn", List.of("harness"), "Which pitch?", asked));
    }

    @Test
    void chartsQueuedAndParkedWorkInQueueOrderAndCountsWhatItLeavesOut() {
        List<Task> queued = IntStream.rangeClosed(1, 22).mapToObj(index -> ship("work-" + index, "Queued work " + index, PresenterFixtures.AT.plusSeconds(index)))
                .toList();
        ParkedTask parked = new ParkedTask(PresenterFixtures.heldHorn(), null, List.of());

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(parked), queued, List.of(), List.of()));

        assertThat(sitrep.chartedTotal()).isEqualTo(23);
        assertThat(sitrep.charted()).hasSize(SitrepConsolePresenter.CHARTED_SHOWN);
        assertThat(sitrep.charted()).extracting(ConsoleSitrep.Charted::task).startsWith("fog-horn", "work-1", "work-2").endsWith("work-19");
        assertThat(presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(parked), List.of(), List.of(), List.of())).charted())
                .singleElement()
                .extracting(ConsoleSitrep.Charted::title, ConsoleSitrep.Charted::waiting)
                .containsExactly("Tune the horn", "deferred until 2026-11-01");
    }

    @Test
    void listsRecentlyLandedWorkWithItsDraftAndCountsItAll() {
        List<LandedTask> landed = IntStream.rangeClosed(1, 12).mapToObj(index -> landed("landed-" + index)).toList();

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(), List.of(), landed, List.of()));

        assertThat(sitrep.landedTotal()).isEqualTo(12);
        assertThat(sitrep.landed()).hasSize(SitrepConsolePresenter.LANDED_SHOWN);
        assertThat(sitrep.landed().getFirst().draft()).isEqualTo(DRAFT.url());
    }

    @Test
    void carriesTheLinksOfEveryTaskItShowsKeyedByTask() {
        Task horn = ship("horn", "Tune the horn");
        TaskLinks hornLinks = new TaskLinks("SVC-7", "https://jira.example.org/browse/SVC-7", null, null, null, null, List.of("D58"), null);
        List<Task> asked = new ArrayList<>();

        ConsoleSitrep sitrep = presenter.present(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(new OngoingTask(horn, null, null, null, null)), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of()), NOW, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT, Presence.presentSince(NOW), SpeechState.off(NOW), tasks -> {
                    asked.addAll(tasks);
                    return Map.of(horn.id(), hornLinks);
                }, _ -> Map.of());

        assertThat(asked).extracting(Task::id).containsExactly(horn.id());
        assertThat(sitrep.links()).containsExactly(Map.entry("horn", hornLinks));
    }

    @Test
    void writesTheDocumentTheConsoleReads() {
        ConsoleSitrep sitrep = presented(snapshot(theLampDecision(), DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        String json = new JsonMapper().writeValueAsString(sitrep);

        assertThat(json).contains("\"schema\":\"edi-sitrep.v1\"", "\"generated\":\"2026-10-15T10:30:00Z\"", "\"zone\":\"UTC\"", "\"number\":\"D58\"",
                "\"recommended\":{\"key\":\"A\",\"why\":\"it is enough\"}", "\"boards\":[]", "\"reviews\":[]", "\"workerQuestions\":[]", "\"landedTotal\":0", "\"chartedTotal\":0",
                "\"speech\":{\"state\":\"off\",\"since\":\"2026-10-15T10:30:00Z\",\"words\":\"\"}");
    }

    @Test
    void showsASpeechErrorWithItsCauseSinceTheCoreSawIt() {
        SpeechState failed = new SpeechState(SpeechCondition.ERROR, PresenterFixtures.AT, "the speech program is not installed at /opt/edi/edi-speech");
        SpeechState dropped = new SpeechState(SpeechCondition.DROPPED, NOW, "the reply was not ready within PT10S");

        ConsoleSitrep failing = presenter.present(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of()), NOW, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT, Presence.presentSince(NOW), failed, _ -> Map.of(), _ -> Map.of());
        ConsoleSitrep idle = presenter.present(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of()), NOW, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT, Presence.presentSince(NOW), dropped, _ -> Map.of(), _ -> Map.of());

        assertThat(failing.speech()).isEqualTo(new SpeechShown("error", PresenterFixtures.AT, "the speech program is not installed at /opt/edi/edi-speech"));
        assertThat(idle.speech()).isEqualTo(new SpeechShown("idle", NOW, "the reply was not ready within PT10S"));
    }

    @Test
    void showsAPlanUnderwayAsOneRowWithItsCountsItsStripAndItsNextSlice() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(6, Map.of(1, TaskStage.RETIRED, 2, TaskStage.LANDED, 3, TaskStage.WORKING));
        List<OngoingTask> working = List.of(new OngoingTask(plan.slices().get(2).task(), null, null, null, null));

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, working, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(plan)));

        assertThat(sitrep.atWork()).isEmpty();
        assertThat(sitrep.plansAtWork()).isEmpty();
        assertThat(sitrep.plansStandingStill()).singleElement().satisfies(row -> {
            assertThat(row.key()).isEqualTo("HRN-40");
            assertThat(row.title()).isEqualTo("Light the harbour");
            assertThat(row.project()).isEqualTo("harness");
            assertThat(row.total()).isEqualTo(6);
            assertThat(row.stages()).extracting(ConsoleSitrep.StageCount::stage, ConsoleSitrep.StageCount::count)
                    .containsExactly(tuple("queued", 3L), tuple("working", 1L), tuple("landed", 2L));
            assertThat(row.slices()).extracting(ConsoleSitrep.PlanSlice::number, ConsoleSitrep.PlanSlice::stage)
                    .containsExactly(tuple(1, "landed"), tuple(2, "landed"), tuple(3, "working"), tuple(4, "queued"), tuple(5, "queued"), tuple(6, "queued"));
            assertThat(row.slices().get(2)).extracting(ConsoleSitrep.PlanSlice::task, ConsoleSitrep.PlanSlice::title, ConsoleSitrep.PlanSlice::comingBack)
                    .containsExactly("slice-3", "Slice 3", null);
            assertThat(row.next()).extracting(ConsoleSitrep.NextSlice::number, ConsoleSitrep.NextSlice::waitsFor).containsExactly(4, "after 3 merged");
        });
    }

    @Test
    void namesTheWaitOutsideThePlanThatStillHoldsTheNextSliceOnceItsWaitInThePlanIsMet() {
        PlanStandings harbour = PlanFixtures.lightTheHarbour(5, Map.of(1, TaskStage.RETIRED, 2, TaskStage.RETIRED, 3, TaskStage.MERGED));
        PlanStandings plan = withTheFourthSliceDispatchedResearchFirst(harbour);

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(plan)));

        assertThat(sitrep.plansStandingStill()).singleElement().extracting(ConsoleSitrep.OngoingPlan::next)
                .isEqualTo(new ConsoleSitrep.NextSlice(4, "Slice 4", "waits for plan-work-on-slice-4 to land (working)"));
    }

    @Test
    void saysWhyASliceOfAPlanIsChangingAndThatItComesBack() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(4, Map.of(1, TaskStage.RETIRED, 2, TaskStage.WORKING, 3, TaskStage.CHANGING));
        List<OngoingTask> ongoing = List.of(new OngoingTask(plan.slices().get(1).task(), null, null, null, null),
                new OngoingTask(plan.slices().get(2).task(), null, null, null, "the captain closed its request"));

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, ongoing, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(plan)));

        assertThat(sitrep.plansStandingStill()).singleElement().satisfies(row -> assertThat(row.slices())
                .extracting(ConsoleSitrep.PlanSlice::number, ConsoleSitrep.PlanSlice::comingBack)
                .containsExactly(tuple(1, null), tuple(2, null), tuple(3, "the captain closed its request"), tuple(4, null)));
    }

    @Test
    void marksASliceOfAPlanWhoseWorkerStoppedOnAnErrorWithTheTimeOfItsStopWhetherItIsOngoingOrFinishing() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(5, Map.of(1, TaskStage.RETIRED, 2, TaskStage.WORKING, 3, TaskStage.WORKING, 4, TaskStage.READY));
        Instant stoppedAt = NOW.minus(Duration.ofMinutes(15));
        Task second = plan.slices().get(1).task();
        Task third = plan.slices().get(2).task();
        Task fourth = plan.slices().get(3).task();
        List<OngoingTask> ongoing = List.of(new OngoingTask(second, workerOn(second), null, null, null),
                new OngoingTask(third, stoppedOnAnError(third, stoppedAt), null, null, null));

        ConsoleSitrep sitrep = presented(snapshot(stoppedOnAnErrorAt(stoppedAt, third, fourth), DealtWith.NOTHING, ongoing, List.of(),
                List.of(new FinishingTask(fourth, null, List.of(), List.of())), List.of(), List.of(), List.of(), List.of(plan)));

        assertThat(sitrep.plansAtWork()).singleElement().satisfies(row -> assertThat(row.slices())
                .extracting(ConsoleSitrep.PlanSlice::number, ConsoleSitrep.PlanSlice::stoppedOnAnErrorAt)
                .containsExactly(tuple(1, null), tuple(2, null), tuple(3, stoppedAt), tuple(4, stoppedAt), tuple(5, null)));
    }

    @Test
    void marksTheSlicesItTookOutOfOngoingAndNotTheOnesStillFinishing() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(4, Map.of(1, TaskStage.WORKING, 2, TaskStage.DELIVERED, 3, TaskStage.READY));
        List<OngoingTask> ongoing = List.of(new OngoingTask(plan.slices().get(0).task(), null, null, null, null),
                new OngoingTask(plan.slices().get(1).task(), null, null, null, "its worker reported done"));

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, ongoing, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(plan)));

        assertThat(sitrep.plansStandingStill()).singleElement().satisfies(row -> assertThat(row.slices())
                .extracting(ConsoleSitrep.PlanSlice::number, ConsoleSitrep.PlanSlice::ongoing)
                .containsExactly(tuple(1, true), tuple(2, true), tuple(3, false), tuple(4, false)));
    }

    @Test
    void chartsNoQueuedSliceOfAPlanUnderway() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(3, Map.of(1, TaskStage.RETIRED));

        ConsoleSitrep sitrep = presented(snapshot(NOTHING_WAITING, DealtWith.NOTHING, List.of(), List.of(), List.of(), List.of(),
                Stream.concat(plan.slices().stream().map(SliceStanding::task).filter(task -> task.stage() == TaskStage.QUEUED), Stream.of(ship("lamp", "Light the lamp")))
                        .toList(),
                List.of(), List.of(plan)));

        assertThat(sitrep.charted()).extracting(ConsoleSitrep.Charted::task).containsExactly("lamp");
    }

    private static PlanStandings withTheFourthSliceDispatchedResearchFirst(PlanStandings harbour) {
        SliceStanding fourth = harbour.slices().get(3);
        List<Wait> waits = Stream.concat(fourth.waits().stream(), Stream.of(Wait.afterLanded(new TaskId("plan-work-on-slice-4"), TaskStage.WORKING))).toList();
        SliceStanding waitingOnItsResearch = new SliceStanding(fourth.slice(), fourth.task(), waits, true);
        return new PlanStandings(harbour.plan(), harbour.slices().stream().map(standing -> standing == fourth ? waitingOnItsResearch : standing).toList());
    }

    private static WaitingOnTheCaptain theLampDecision() {
        return new WaitingOnTheCaptain(List.of(new OpenDecision(PresenterFixtures.openDecision(), PresenterFixtures.captainItem(), false)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private static WaitingOnTheCaptain stoppedOnAnErrorAt(Instant stoppedAt, Task... tasks) {
        return new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                Stream.of(tasks).map(task -> new ErrorStoppedWorker(task, stoppedAt, Duration.between(stoppedAt, NOW))).toList());
    }

    private ConsoleSitrep presented(FleetSnapshot fleet) {
        return presenter.present(fleet, NOW, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT, Presence.presentSince(NOW), SpeechState.off(NOW), _ -> Map.of(), _ -> Map.of());
    }

    private static Task ship(String id, String title) {
        return ship(id, title, PresenterFixtures.AT);
    }

    private static Task ship(String id, String title, Instant filed) {
        return Task.queued(new TaskId(id), new Intake(TaskKind.SHIP, title, List.of(new ProjectName("harness")), null, null, List.of(), null, null), "", filed);
    }

    private static Task at(Task task, TaskStage stage) {
        return new Task(task.id(), task.intake(), stage, "", Holds.none(), task.created(), null);
    }

    private static Task keyed(Task task, String key) {
        return task.keyedOn(WorkKey.parse(key));
    }

    private static Worker workerOn(Task task) {
        return Worker.launched(WorkerId.first(task.id()), UUID.randomUUID(), CategoryId.IMPLEMENTATION,
                new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH), new WorkerWindow("edi", 1L, PresenterFixtures.AT, "@1", 2L),
                new WorkerLaunch(LaunchKind.DISPATCH, PresenterFixtures.AT, new BootId("boot"), LoginName.DEFAULT));
    }

    private static Worker stoppedOnAnError(Task task, Instant stoppedAt) {
        return workerOn(task).promptSubmitted(stoppedAt).stoppedOnAnError(new ErrorStop(stoppedAt, "overloaded"));
    }

    private static Worker doneOn(Task task) {
        return workerOn(task).reported(new StatusReport(StatusState.DONE, null, null, "Delivered."), NOW);
    }

    private static Delivery delivery(Task task) {
        return new Delivery(task.id(), DRAFT, true, "abc123", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, MergeRequestState.OPEN, null, null, null, NOW, NOW, null, false);
    }

    private static LandedTask landed(String id) {
        Task task = ship(id, "Landed " + id);
        return new LandedTask(task, delivery(task));
    }

    private static FleetSnapshot snapshot(WaitingOnTheCaptain waiting, DealtWith dealtWith, List<OngoingTask> ongoing, List<ChangingRequest> changing,
            List<FinishingTask> finishing, List<ParkedTask> parked, List<Task> queued, List<LandedTask> landed, List<PlanStandings> plans) {
        return new FleetSnapshot(waiting, dealtWith, ongoing, changing, finishing, parked, queued, landed, plans, NOW, Map.of());
    }
}
