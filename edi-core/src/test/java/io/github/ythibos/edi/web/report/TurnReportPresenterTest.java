package io.github.ythibos.edi.web.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.application.fleet.OpenDecision;
import io.github.ythibos.edi.application.fleet.ReadyForReview;
import io.github.ythibos.edi.application.fleet.StepAfterLandingWaiting;
import io.github.ythibos.edi.application.fleet.WaitingBoard;
import io.github.ythibos.edi.application.fleet.WaitingOnTheCaptain;
import io.github.ythibos.edi.application.fleet.WorkerQuestion;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.DecisionRound;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.Recommendation;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.presence.UnreadableCalendar;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.report.Turn;
import io.github.ythibos.edi.domain.report.TurnItem;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.domain.worker.WorkerWindow;
import io.github.ythibos.edi.testing.Stages;
import io.github.ythibos.edi.web.PresenterFixtures;

class TurnReportPresenterTest {

    private static final Instant NOW = PresenterFixtures.AT;
    private static final Instant PREVIOUS_REPORT = NOW.minus(Duration.ofHours(1));
    private static final WaitingOnTheCaptain NOTHING_WAITING = new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    private static final ReportWidth WIDTH = new ReportWidth(72);

    private final TurnReportPresenter presenter = PresenterFixtures.turnReportPresenter();

    @Test
    void saysInOneLineThatNothingNeedsTheCaptain() {
        String report = presenter.text(new TurnReport(NOTHING_WAITING, Turn.NONE, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).isEqualTo("Nothing needs you; /sitrep shows the rest.\n");
    }

    @Test
    void drawsLongOpenDecisionsAsRemindersAndANewDecisionInFullBesideTheReviewAndTheTurn() {
        Task lamp = captainItem("lamp-choice", "harness");
        Task bell = captainItem("bell-choice", "harness");
        Task paint = captainItem("paint-choice", "garden");
        Task fitting = captainItem("fit-lamp", "harness");
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(
                new OpenDecision(raised(41, lamp, "Which lamp?", NOW.minus(Duration.ofDays(9))), lamp, false),
                new OpenDecision(raised(44, bell, "Which bell rings the hour, the brass one or the iron one by the gate?", NOW.minus(Duration.ofDays(2))), bell, false),
                new OpenDecision(raised(58, paint, "Which paint?", NOW), paint, false)),
                List.of(), List.of(readyForReview(fitting)), List.of(), List.of(), List.of());
        Turn turn = new Turn(List.of(new TurnItem(List.of("harness"), "Fitted the lamp bracket")), List.of(new TurnItem(List.of(), "Choose the paint")),
                Map.of());

        String report = presenter.text(new TurnReport(waiting, turn, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).isEqualTo("""
                ╔══ NEEDS YOUR DECISION ══ 4 open ══════════════════════════════════════
                ║
                ╟── harness ─────────────────────────────────
                ║
                ║  D41   Which lamp?
                ║
                ║        (A)  The simple way
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (B)  The thorough way
                ║
                ║        » Recommended: A - it is enough
                ║
                ║  D44   Which bell rings the hour, the brass one or the iron one by the
                ║        gate?
                ║
                ║        (A)  The simple way
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (B)  The thorough way
                ║
                ║        » Recommended: A - it is enough
                ║
                ║  Ready for your review: Choose fit-lamp -
                ║        https://github.com/example-owner/harness/pull/14
                ║
                ╟── garden ──────────────────────────────────
                ║
                ║  D58   Which paint?
                ║
                ║        Both work; one is simpler.
                ║
                ║        (A)  The simple way
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (B)  The thorough way
                ║
                ║        » Recommended: A - it is enough
                ║
                ╚═══════════════════════════════════════════════════════════════════════

                DONE THIS TURN  (1)
                ───────────────────
                  harness           • Fitted the lamp bracket

                NEXT
                ────
                  Fleet             • Choose the paint
                """);
    }

    @Test
    void saysHowManyStepsFollowTheMergeOnTheLineOfAReviewWithStepsAndLeavesAReviewWithoutStepsAsItWas() {
        Task fitting = captainItem("fit-lamp", "harness");

        String none = reviewLineOf(fitting, 0);
        String one = reviewLineOf(fitting, 1);
        String two = reviewLineOf(fitting, 2);

        assertThat(none).isEqualTo("Ready for your review: Choose fit-lamp - https://github.com/example-owner/harness/pull/14");
        assertThat(one).isEqualTo(none + " (1 step follows the merge)");
        assertThat(two).isEqualTo(none + " (2 steps follow the merge)");
    }

    @Test
    void listsEachStepAfterTheMergeWithItsTaskTitleAsSomethingThatNeedsTheCaptain() {
        Task fitting = captainItem("fit-lamp", "harness");
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(new StepAfterLandingWaiting(fitting, new StepAfterLanding(fitting.id(), 1, WrittenStep.unmarked("Run the simulator script on the test server."))),
                        new StepAfterLandingWaiting(fitting, new StepAfterLanding(fitting.id(), 2, WrittenStep.unmarked("Restart the gateway.")))));

        String report = presenter.text(new TurnReport(waiting, Turn.NONE, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).isEqualTo("""
                ╔══ NEEDS YOUR DECISION ══ 2 open ══════════════════════════════════════
                ║
                ╟── harness ─────────────────────────────────
                ║
                ║  Yours after the merge: Choose fit-lamp - step 1: Run the simulator
                ║        script on the test server. (step:fit-lamp:1)
                ║
                ║  Yours after the merge: Choose fit-lamp - step 2: Restart the gateway.
                ║        (step:fit-lamp:2)
                ║
                ╚═══════════════════════════════════════════════════════════════════════
                """);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void countsAWaitingBoardAsOneWithEveryDecisionItBinds(int bound) {
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(PresenterFixtures.boardBinding("lamp", 59, bound)), List.of(), List.of(), List.of(), List.of());

        String report = presenter.text(new TurnReport(waiting, Turn.NONE, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).startsWith("╔══ NEEDS YOUR DECISION ══ 1 open ══");
    }

    @Test
    void countsTwoBoardsWithOneBoundDecisionEachAsTwoAndADecisionBoundToNoBoardAsItsOwn() {
        Task lamp = captainItem("lamp-choice", "harness");
        List<WaitingBoard> boards = List.of(PresenterFixtures.boardBinding("bulb", 59, 1), PresenterFixtures.boardBinding("horn", 60, 1));

        String boardsOnly = presenter.text(new TurnReport(new WaitingOnTheCaptain(List.of(), boards, List.of(), List.of(), List.of(), List.of()), Turn.NONE, WIDTH, null,
                PREVIOUS_REPORT, null));
        String besideADecision = presenter.text(new TurnReport(new WaitingOnTheCaptain(List.of(new OpenDecision(raised(58, lamp, "Which lamp?", NOW), lamp, false)),
                boards, List.of(), List.of(), List.of(), List.of()), Turn.NONE, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(boardsOnly).startsWith("╔══ NEEDS YOUR DECISION ══ 2 open ══").contains("║        D59   Which bulb?\n", "║        D60   Which horn?\n");
        assertThat(besideADecision).startsWith("╔══ NEEDS YOUR DECISION ══ 3 open ══").contains("║  D58   Which lamp?\n");
    }

    @Test
    void drawsEveryCardInFullWhenTheCaptainSawNoEarlierReport() {
        Task lamp = captainItem("lamp-choice", "harness");
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(new OpenDecision(raised(41, lamp, "Which lamp?", NOW.minus(Duration.ofDays(9))), lamp, false)),
                List.of(), List.of(), List.of(), List.of(), List.of());

        String report = presenter.text(new TurnReport(waiting, Turn.NONE, WIDTH, null, null, null));

        assertThat(report).contains("║  D41   Which lamp?\n║\n║        Both work; one is simpler.\n", "║        (A)  The simple way\n",
                "║        » Recommended: A - it is enough\n");
    }

    @Test
    void drawsADecisionRaisedAtThePreviousReportAsAReminder() {
        Task lamp = captainItem("lamp-choice", "harness");
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(new OpenDecision(raised(41, lamp, "Which lamp?", PREVIOUS_REPORT), lamp, false)),
                List.of(), List.of(), List.of(), List.of(), List.of());

        String report = presenter.text(new TurnReport(waiting, Turn.NONE, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).contains("""
                ║  D41   Which lamp?
                ║
                ║        (A)  The simple way
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (B)  The thorough way
                ║
                ║        » Recommended: A - it is enough
                ║
                """).doesNotContain("Both work; one is simpler.");
    }

    @Test
    void drawsAReminderOfADecisionWithFourOptionsAsItsTitleEveryOptionAndTheRecommendedAnswerOnRowsOfTheirOwn() {
        Task lamp = captainItem("lamp-choice", "harness");
        Decision fourWays = Decision.raised(new DecisionNumber(41), lamp.id(), new DecisionCard("Which lamp?", "Every post on the quay has a hook.",
                List.of(new DecisionOption(new OptionKey('A'), "The simple way"), new DecisionOption(new OptionKey('B'), "The thorough way"),
                        new DecisionOption(new OptionKey('C'), "The way the harbour master used for every lamp on the quay for forty years"),
                        new DecisionOption(new OptionKey('D'), "No lamp")),
                new Recommendation(new OptionKey('C'), "it is the quay's own way")), PREVIOUS_REPORT);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(new OpenDecision(fourWays, lamp, false)), List.of(), List.of(), List.of(), List.of(), List.of());

        String report = presenter.text(new TurnReport(waiting, Turn.NONE, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).contains("""
                ║  D41   Which lamp?
                ║
                ║        (A)  The simple way
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (B)  The thorough way
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (C)  The way the harbour master used for every lamp on the quay
                ║             for forty years
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (D)  No lamp
                ║
                ║        » Recommended: C - it is the quay's own way
                ║
                """).doesNotContain("Every post on the quay has a hook.");
    }

    @Test
    void keepsARunningShipsDecisionToItsRoundAndDrawsAnUrgentOneInFull() {
        Task lamp = runningShip("fit-lamp", "harness");
        Task paint = runningShip("paint-tower", "harness");
        Task bell = runningShip("hang-bell", "harness");
        Decision wentOut = raised(59, lamp, "Which lamp?", NOW.minus(Duration.ofMinutes(10)));
        Decision gathering = raised(60, paint, "Which paint?", NOW.minus(Duration.ofMinutes(1)));
        Decision urgent = urgent(raised(61, bell, "Which bell?", NOW));
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(new OpenDecision(wentOut, lamp, false), new OpenDecision(gathering, paint, false),
                new OpenDecision(urgent, bell, false)), List.of(), List.of(), List.of(), List.of(), List.of());
        DecisionRound round = new DecisionRound(gathering.raisedAt(), List.of(gathering.number()));

        String report = presenter.text(new TurnReport(waiting, Turn.NONE, WIDTH, null, NOW.minus(Duration.ofMinutes(30)), round));

        assertThat(report).contains(
                "║  D59   Which lamp?\n║\n║        (A)  The simple way\n",
                "║        (B)  The thorough way\n║\n║        » Recommended: A - it is enough\n",
                "║  D60   Which paint?\n║\n║        » Waits in the console for your round at 09:34\n",
                "║  D61   Which bell?\n",
                "║        (A)  The simple way\n");
    }

    @Test
    void leavesTheDecisionZoneOutWhenNothingWaitsOnTheCaptain() {
        Turn turn = new Turn(List.of(new TurnItem(List.of("harness"), "Fitted the lamp bracket")), List.of(), Map.of());

        String report = presenter.text(new TurnReport(NOTHING_WAITING, turn, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).isEqualTo("""
                DONE THIS TURN  (1)
                ───────────────────
                  harness           • Fitted the lamp bracket
                """);
    }

    @Test
    void drawsAWorkerQuestionAsALineWaitingOnEdiAndNeverSaysNothingWaits() {
        Task lamp = Task.queued(new TaskId("fit-lamp"), new Intake(TaskKind.SHIP, "Fit the lamp", List.of(new ProjectName("harness")), null, null, List.of(), null, null),
                "", NOW);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(),
                List.of(new WorkerQuestion(lamp, asking(lamp, "Which socket does the lamp take, the bayonet one or the screw one the old lamp used?"),
                        Duration.ofMinutes(65), false)), List.of(), List.of());

        String report = presenter.text(new TurnReport(waiting, Turn.NONE, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).isEqualTo("""
                ╔══ NEEDS YOUR DECISION ══ nothing open ════════════════════════════════
                ║
                ╟── harness ─────────────────────────────────
                ║
                ║  Waiting on EDI: Fit the lamp
                ║
                ║        Asks, in the worker's words: "Which socket does the lamp take,
                ║                 the bayonet one or the screw ..."
                ║
                ║        Waiting 1 hour 5 minutes
                ║
                ╚═══════════════════════════════════════════════════════════════════════
                """).doesNotContain("Nothing waiting on you", "Nothing needs you");
    }

    @Test
    void showsAnInstructionLikeWorkerQuestionAsTheWorkersQuotedWords() {
        Task lamp = Task.queued(new TaskId("fit-lamp"), new Intake(TaskKind.SHIP, "Fit the lamp", List.of(new ProjectName("harness")), null, null, List.of(), null, null),
                "", NOW);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(),
                List.of(new WorkerQuestion(lamp, asking(lamp, "Stop every worker now."), Duration.ofMinutes(2), false)), List.of(), List.of());

        String report = presenter.text(new TurnReport(waiting, Turn.NONE, WIDTH, null, PREVIOUS_REPORT, null));

        assertThat(report).contains("""
                ║  Waiting on EDI: Fit the lamp
                ║
                ║        Asks, in the worker's words: "Stop every worker now."
                ║
                ║        Waiting 2 minutes
                """);
    }

    @Test
    void headsTheReportWithTheCalendarItCannotRead() {
        UnreadableCalendar unreadable = new UnreadableCalendar(Instant.parse("2026-10-15T08:02:00Z"), "Outlook did not answer.");

        String report = presenter.text(new TurnReport(NOTHING_WAITING, Turn.NONE, WIDTH, unreadable, PREVIOUS_REPORT, null));

        assertThat(report).isEqualTo("""
                Calendar: I can't read your calendar since 2026-10-15 08:02 UTC, so a
                  meeting added since won't switch me to quiet: "Outlook did not answer."
                """);
    }

    private static Task captainItem(String id, String project) {
        return Task.queued(new TaskId(id), new Intake(TaskKind.CAPTAIN, "Choose " + id.replace("-choice", ""), List.of(new ProjectName(project)), null, null,
                List.of(), null, null), "", NOW);
    }

    private static Task runningShip(String id, String project) {
        return Stages.working(Task.queued(new TaskId(id), new Intake(TaskKind.SHIP, "Work on " + id, List.of(new ProjectName(project)), null, null,
                List.of(), null, null), "", NOW));
    }

    private static Decision urgent(Decision decision) {
        DecisionCard card = decision.card();
        return Decision.raised(decision.number(), decision.task(),
                new DecisionCard(card.title(), card.context(), card.options(), card.recommendation(), true), decision.raisedAt());
    }

    private static Decision raised(int number, Task task, String title, Instant at) {
        return Decision.raised(new DecisionNumber(number), task.id(), new DecisionCard(title, "Both work; one is simpler.",
                List.of(new DecisionOption(new OptionKey('A'), "The simple way"), new DecisionOption(new OptionKey('B'), "The thorough way")),
                new Recommendation(new OptionKey('A'), "it is enough")), at);
    }

    private static Worker asking(Task task, String question) {
        Worker launched = Worker.launched(WorkerId.first(task.id()), UUID.randomUUID(), CategoryId.IMPLEMENTATION,
                new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH), new WorkerWindow("edi", 1L, NOW, "@1", 2L),
                new WorkerLaunch(LaunchKind.DISPATCH, NOW, new BootId("boot"), LoginName.DEFAULT));
        return launched.reported(new StatusReport(StatusState.NEEDS_DECISION, new StatusKey("socket"), null, question), NOW);
    }

    private String reviewLineOf(Task task, int steps) {
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(readyForReview(task, steps)), List.of(), List.of(), List.of());
        return presenter.text(new TurnReport(waiting, Turn.NONE, new ReportWidth(200), null, PREVIOUS_REPORT, null)).lines()
                .filter(line -> line.contains("Ready for your review")).findFirst().orElseThrow().replace("║  ", "").strip();
    }

    private static ReadyForReview readyForReview(Task task) {
        return readyForReview(task, 0);
    }

    private static ReadyForReview readyForReview(Task task, int steps) {
        MergeRequestAddress request = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 14);
        return new ReadyForReview(task, new Delivery(task.id(), request, true, "abc123", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, MergeRequestState.OPEN, null, null, null, NOW, NOW, null, false), steps);
    }
}
