package io.github.ythibos.edi.web.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.application.fleet.ErrorStoppedWorker;
import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.application.fleet.FinishingTask;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.LandedTask;
import io.github.ythibos.edi.application.fleet.ParkedTask;
import io.github.ythibos.edi.application.fleet.OngoingTask;
import io.github.ythibos.edi.application.fleet.OpenDecision;
import io.github.ythibos.edi.application.fleet.ReadyForReview;
import io.github.ythibos.edi.application.fleet.WaitingBoard;
import io.github.ythibos.edi.application.fleet.WaitingOnTheCaptain;
import io.github.ythibos.edi.application.fleet.WorkerQuestion;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.plan.SliceStanding;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.testing.PlanFixtures;
import io.github.ythibos.edi.domain.board.BoardBinding;
import io.github.ythibos.edi.domain.board.BoardId;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.Recommendation;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.presence.UnreadableCalendar;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.update.UpdateWorth;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.HeavyRun;
import io.github.ythibos.edi.domain.worker.HeavyRuns;
import io.github.ythibos.edi.domain.worker.HeavyRuns.WorkerRun;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.domain.worker.WorkerWindow;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.UnwrittenAnswers;

class CaptainReportPresenterTest {

    private static final String MISSING_POWERSHELL = "powershell.exe is neither on the PATH nor at"
            + " /mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe; name its place under windows.powershell in the machine profile.";

    private static final WaitingOnTheCaptain NOTHING_WAITING = new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    private static final Instant FIRST_DAY = Instant.parse("2026-10-13T08:00:00Z");

    private final CaptainReportPresenter presenter = PresenterFixtures.captainReportPresenter();

    @Test
    void replacesEveryGlyphThatCouldWidenALineAndJoinsBrokenLines() {
        Decision decision = Decision.raised(new DecisionNumber(58), new TaskId("lamp-choice"), new DecisionCard(
                "Which lamp 💡?",
                "Both work;\nthe oil one\tsmokes.",
                List.of(new DecisionOption(new OptionKey('A'), "LED ⭐")),
                new Recommendation(new OptionKey('A'), "it lasts 永")), PresenterFixtures.AT);
        Task shipped = Task.queued(new TaskId("ship-lamp"), new Intake(TaskKind.SHIP, "Shipped 🚀 today – Café €5", List.of(new ProjectName("harness")), null,
                null, List.of(), null, null), "", FIRST_DAY);

        String report = rendered(snapshot(waitingFor(decision), List.of(new OngoingTask(shipped, null, null, null, null)), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(report).contains(
                "║  D58   Which lamp ??\n",
                "║        Both work; the oil one smokes.\n",
                "║        (A)  LED ?\n",
                "║        » Recommended: A - it lasts ?\n",
                "  harness           • Shipped ? today – Café €5 - waits on nobody for 2 days, stale\n");
    }

    @Test
    void drawsAFullCardWithTwoOptionsSeparatedByARuleAndTheRecommendationOnItsOwnRow() {
        Decision decision = Decision.raised(new DecisionNumber(58), new TaskId("lamp-choice"), new DecisionCard("Which lamp?", "Both work; one is simpler.",
                List.of(new DecisionOption(new OptionKey('A'), "The simple way"), new DecisionOption(new OptionKey('B'), "The thorough way")),
                new Recommendation(new OptionKey('A'), "it is enough")), PresenterFixtures.AT);

        String report = rendered(snapshot(waitingFor(decision), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(report).contains("""
                ║  D58   Which lamp?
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
                """);
    }

    @Test
    void drawsAFullCardWithFourOptionsAndIndentsAWrappedOptionUnderItsOwnText() {
        Decision decision = Decision.raised(new DecisionNumber(58), new TaskId("lamp-choice"), new DecisionCard("Which lamp?", "",
                List.of(new DecisionOption(new OptionKey('A'), "Fit the brass lamp that hangs from the hook by the harbour door and burns oil all night long"),
                        new DecisionOption(new OptionKey('B'), "Fit the iron lamp"), new DecisionOption(new OptionKey('C'), "Fit no lamp"),
                        new DecisionOption(new OptionKey('D'), "Ask the harbour master")),
                new Recommendation(new OptionKey('B'), "it is the one the quay already has")), PresenterFixtures.AT);

        String report = presenter.text(new CaptainReport(
                snapshot(waitingFor(decision), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()),
                new ReportWidth(72), Presence.presentSince(TestHome.START), null, null, null, null));

        assertThat(report).contains("""
                ║  D58   Which lamp?
                ║
                ║        (A)  Fit the brass lamp that hangs from the hook by the harbour
                ║             door and burns oil all night long
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (B)  Fit the iron lamp
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (C)  Fit no lamp
                ║
                ║        ┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄
                ║
                ║        (D)  Ask the harbour master
                ║
                ║        » Recommended: B - it is the one the quay already has
                ║
                """);
    }

    @Test
    void listsTheFiveNewestFiledTasksOfAQuietBacklogAndCountsTheRest() {
        List<Task> queueOrder = List.of(
                filed("anchor", 0), filed("bell", 2), filed("chart", 1), filed("davit", 2), filed("ensign", 0), filed("fender", 1), filed("gangway", 0));

        String report = rendered(snapshot(NOTHING_WAITING, List.of(), List.of(), List.of(), List.of(), queueOrder, List.of(), List.of()));

        assertThat(report).endsWith("""

                CHARTED NEXT  (7)
                ─────────────────
                  harness           • Stow the bell
                                    • Stow the davit
                                    • Stow the chart
                                    • Stow the fender
                                    • Stow the anchor
                  (+2 more queued)
                """);
    }

    @Test
    void countsAWaitingBoardAndARequestReadyForReviewInTheDecisionZoneWithTheirLinks() {
        Task research = filed("lamp-research", 0);
        Task lamp = filed("fit-lamp", 0);
        Board board = new Board(new BoardId(3), research.id(), "/tmp/board.html", BoardRounds.LINK, List.of(), 0, 1, FIRST_DAY, null, null);
        MergeRequestAddress request = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 14);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(new WaitingBoard(board, research, List.of())),
                List.of(new ReadyForReview(lamp, new Delivery(lamp.id(), request, true, "abc123", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, MergeRequestState.OPEN, null, null, null, FIRST_DAY, FIRST_DAY, null, false, List.of(), false), 0)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        String report = rendered(snapshot(waiting, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(report).contains(
                "╔══ NEEDS YOUR DECISION ══ 2 open ══",
                "╟── harness ───",
                "║  Research waiting for your answers: Stow the lamp-research, 1 question waiting at " + BoardRounds.LINK + "\n",
                "║  Ready for your review: Stow the fit-lamp - https://github.com/example-owner/harness/pull/14\n")
                .doesNotContain("Nothing waiting on you");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void countsAWaitingBoardAsOneWithEveryDecisionItBinds(int bound) {
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(PresenterFixtures.boardBinding("lamp", 59, bound)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        String report = rendered(snapshot(waiting, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(report).contains("╔══ NEEDS YOUR DECISION ══ 1 open ══");
    }

    @Test
    void countsTwoBoardsWithOneBoundDecisionEachAsTwoAndADecisionBoundToNoBoardAsItsOwn() {
        WaitingOnTheCaptain boardsOnly = new WaitingOnTheCaptain(List.of(),
                List.of(PresenterFixtures.boardBinding("lamp", 59, 1), PresenterFixtures.boardBinding("horn", 60, 1)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        WaitingOnTheCaptain besideADecision = new WaitingOnTheCaptain(List.of(new OpenDecision(PresenterFixtures.openDecision(), PresenterFixtures.captainItem(), false)),
                boardsOnly.boards(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        String boards = rendered(snapshot(boardsOnly, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));
        String beside = rendered(snapshot(besideADecision, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(boards).contains("╔══ NEEDS YOUR DECISION ══ 2 open ══", "║        D59   Which lamp?\n", "║        D60   Which horn?\n");
        assertThat(beside).contains("╔══ NEEDS YOUR DECISION ══ 3 open ══", "║  D58   Which lamp?\n");
    }

    @Test
    void saysNothingWaitsOnlyWhenNeitherADecisionNorAWorkerQuestionWaits() {
        Task lamp = filed("fit-lamp", 0);
        Worker asking = Worker.launched(WorkerId.first(lamp.id()), UUID.randomUUID(), CategoryId.IMPLEMENTATION,
                        new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH), new WorkerWindow("edi", 1L, FIRST_DAY, "@1", 2L),
                        new WorkerLaunch(LaunchKind.DISPATCH, FIRST_DAY, new BootId("boot"), LoginName.DEFAULT))
                .reported(new StatusReport(StatusState.BLOCKED, new StatusKey("socket"), null, "The socket is missing."), FIRST_DAY);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(),
                List.of(new WorkerQuestion(lamp, asking, Duration.ofMinutes(5))), List.of(), List.of(), List.of(), List.of(), List.of());

        String questioned = rendered(snapshot(waiting, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));
        String quiet = rendered(snapshot(NOTHING_WAITING, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(questioned).contains("╔══ NEEDS YOUR DECISION ══ nothing open ══",
                "║  Waiting on EDI: Stow the fit-lamp\n║\n║        Asks, in the worker's words: \"The socket is missing.\"\n║\n║        Waiting 5 minutes\n").doesNotContain("Nothing waiting on you");
        assertThat(quiet).contains("║  Nothing waiting on you\n").doesNotContain("Waiting on EDI");
    }

    @Test
    void drawsADecisionBoundToAWaitingBoardAsOneLineUnderItWrappedPastItsNumber() {
        Task research = filed("lamp-research", 0);
        Decision decision = Decision.raised(new DecisionNumber(58), research.id(), new DecisionCard(
                "How the harness learns whether a lamp exists in the store and must be fitted again",
                "A long context the board shows in full.",
                List.of(new DecisionOption(new OptionKey('A'), "Fit first")),
                new Recommendation(new OptionKey('A'), "it is proven")), PresenterFixtures.AT);
        Board board = new Board(new BoardId(3), research.id(), "/tmp/board.html", "http://127.0.0.1:4387/s/1", List.of(BoardBinding.byNumber(
                decision.number())), 0, 4, FIRST_DAY, null, null);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(new WaitingBoard(board, research, List.of(new OpenDecision(decision,
                research, false)))), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        String report = presenter.text(new CaptainReport(snapshot(waiting, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()),
                ReportWidth.forPane(64), Presence.presentSince(TestHome.START), null, null, null, null));

        assertThat(report).startsWith("""
                ╔══ NEEDS YOUR DECISION ══ 1 open ════════════════════════════
                ║
                ╟── harness ─────────────────────────────────
                ║
                ║  Research waiting for your answers: Stow the lamp-research,
                ║        4 questions waiting at http://127.0.0.1:4387/s/1
                ║        D58   How the harness learns whether a lamp exists in
                ║              the store and must be fitted again
                ║
                ╚═════════════════════════════════════════════════════════════
                """).doesNotContain("A long context", "Fit first", "Recommended");
    }

    @Test
    void headsTheReportWithTheHeavyRunsThatRunAtOnce() {
        HeavyRuns atOnce = new HeavyRuns(List.of(new WorkerRun(WorkerId.first(new TaskId("fit-lamp")), HeavyRun.NATIVE_BUILD),
                new WorkerRun(WorkerId.first(new TaskId("tune-horn")), HeavyRun.TEST_RUN),
                new WorkerRun(WorkerId.first(new TaskId("mend-sail")), HeavyRun.NATIVE_BUILD)));

        String report = presenter.text(new CaptainReport(snapshot(new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()),
                ReportWidth.forPane(64), Presence.presentSince(TestHome.START), null, atOnce, null, null));

        assertThat(report).startsWith("""
                Builds: fit-lamp's native build, tune-horn's test run and
                  mend-sail's native build run at once; I cap none of them, so
                  each is slower until they finish.

                """);
    }

    @Test
    void headsTheReportWithTheAnswersItCouldNotWriteInTheLastDay() {
        UnwrittenAnswers.Recent unwritten = new UnwrittenAnswers.Recent(2, Instant.parse("2026-10-15T08:12:00Z"));

        String report = presenter.text(new CaptainReport(snapshot(new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()),
                ReportWidth.forPane(64), Presence.presentSince(TestHome.START), null, null, unwritten, null));

        assertThat(report).startsWith("""
                Answers: I could not write 2 answers as JSON in the last day,
                  the last at 2026-10-15 08:12 UTC; edi rules counts them, and
                  my log says why.

                """);
    }

    @Test
    void headsTheReportWithTheSettingThatWouldLetTheCoreFindWindowsPowerShell() {
        String report = presenter.text(new CaptainReport(emptyFleet(), ReportWidth.forPane(72), Presence.presentSince(TestHome.START), null, null, null,
                MISSING_POWERSHELL));

        assertThat(report).startsWith("""
                Windows: powershell.exe is neither on the PATH nor at
                  /mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe; name
                  its place under windows.powershell in the machine profile.

                """);
    }

    @Test
    void namesTheSettingOnceWhenTheUnreadableCalendarAlreadyDoes() {
        UnreadableCalendar unreadable = new UnreadableCalendar(TestHome.START, MISSING_POWERSHELL);

        String report = presenter.text(new CaptainReport(emptyFleet(), ReportWidth.forPane(200), Presence.presentSince(TestHome.START), unreadable, null,
                null, MISSING_POWERSHELL));

        assertThat(report).startsWith("Calendar: I can't read your calendar").doesNotContain("Windows:");
        assertThat(report.split("windows.powershell", -1)).hasSize(2);
    }

    @Test
    void countsATaskWhoseWorkerStoppedOnAnErrorAsAFailureThatStandsStillAndNotAsRunningWork() {
        Task lamp = filed("fit-lamp", 0);
        Task horn = filed("tune-horn", 0);
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(new ErrorStoppedWorker(lamp, FIRST_DAY, Duration.ofMinutes(15))));

        String report = rendered(snapshot(waiting, List.of(new OngoingTask(lamp, stoppedOnAnError(lamp), null, null, null),
                new OngoingTask(horn, workerOn(horn), null, null, null)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));

        assertThat(report).contains("Failed, needs EDI: Stow the fit-lamp - its worker stopped on an error")
                .contains("AT WORK  (1)\n────────────\n  harness           • Stow the tune-horn\n")
                .contains("STANDING STILL  (1)\n───────────────────\n  harness           • Stow the fit-lamp - waits on nobody");
    }

    @Test
    void leavesASliceWhoseWorkerStoppedOnAnErrorOutOfItsPlansWorkingSlicesAndNamesItAsAFailure() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(24, Map.of(1, TaskStage.RETIRED, 2, TaskStage.LANDED, 3, TaskStage.RETIRED, 4, TaskStage.WORKING,
                5, TaskStage.WORKING, 6, TaskStage.WORKING));
        Task fifth = plan.slices().get(4).task();
        WaitingOnTheCaptain waiting = new WaitingOnTheCaptain(List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(new ErrorStoppedWorker(fifth, FIRST_DAY, Duration.ofMinutes(15))));
        List<OngoingTask> ongoing = workingSlicesOf(plan).map(slice -> slice.task() == fifth ? new OngoingTask(fifth, stoppedOnAnError(fifth), null, null, null) : slice)
                .toList();

        String report = rendered(snapshot(waiting, ongoing, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(plan)));

        assertThat(report.replaceAll("\\s+", " "))
                .contains("Failed, needs EDI: HRN-45 Slice 5 - its worker stopped on an error and does nothing - stopped 15 minutes ago")
                .contains("• HRN-40 plan 3 of 24 landed, slices 4 and 6 working - slice 5 stopped on an error")
                .doesNotContain("4 to 6");
    }

    @Test
    void groupsAPlanOnOneOngoingLineInPlaceOfItsWorkingSlices() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(24, Map.of(1, TaskStage.RETIRED, 2, TaskStage.LANDED, 3, TaskStage.RETIRED, 4, TaskStage.WORKING,
                5, TaskStage.WORKING, 6, TaskStage.WORKING));
        Task lamp = filed("lamp", 0);

        String report = rendered(snapshot(NOTHING_WAITING, Stream.concat(workingSlicesOf(plan), Stream.of(new OngoingTask(lamp, null, null, null, null))).toList(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(plan)));

        assertThat(report).contains("""
                AT WORK  (1)
                ────────────
                  harness           • HRN-40 plan 3 of 24 landed, slices 4 to 6 working

                STANDING STILL  (1)
                ───────────────────
                  harness           • Stow the lamp - waits on nobody for 2 days, stale
                """);
        assertThat(report).doesNotContain("Slice 4");
    }

    @Test
    void readsAPlanBetweenSlicesWithoutAWorkingClause() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(24, Map.of(1, TaskStage.RETIRED, 2, TaskStage.LANDED));

        String report = rendered(snapshot(NOTHING_WAITING, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(plan)));

        assertThat(report).contains("  harness           • HRN-40 plan 2 of 24 landed - waits on a worker").doesNotContain("working");
    }

    @Test
    void keepsTheBacklogOutWhileAPlanIsUnderway() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(4, Map.of(1, TaskStage.RETIRED));

        String report = rendered(snapshot(NOTHING_WAITING, List.of(), List.of(), List.of(), List.of(), List.of(filed("lamp", 0)), List.of(),
                List.of(plan)));

        assertThat(report).contains("CHARTED NEXT  (1)\n", "  (+1 queued)\n").doesNotContain("Stow the lamp");
    }

    @Test
    void saysOnThePlanItemWhyASliceIsChangingAndThatItComesBack() {
        PlanStandings plan = PlanFixtures.lightTheHarbour(4, Map.of(1, TaskStage.RETIRED, 2, TaskStage.CHANGING));
        List<OngoingTask> changing = List.of(new OngoingTask(plan.slices().get(1).task(), null, null, null, "the captain closed its request"));

        String report = rendered(snapshot(NOTHING_WAITING, changing, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(plan)));

        assertThat(report.replaceAll("\\s+", " "))
                .contains("• HRN-40 plan 1 of 4 landed - slice 2 changing, back to you when it is ready (the captain closed its request)")
                .doesNotContain("working");
    }

    private static Stream<OngoingTask> workingSlicesOf(PlanStandings plan) {
        return plan.slices().stream().filter(SliceStanding::isWorking).map(standing -> new OngoingTask(standing.task(), workerOn(standing.task()), null, null, null));
    }

    private static WaitingOnTheCaptain waitingFor(Decision decision) {
        return new WaitingOnTheCaptain(List.of(new OpenDecision(decision, PresenterFixtures.captainItem(), false)), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private static FleetSnapshot emptyFleet() {
        return snapshot(NOTHING_WAITING, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }

    private String rendered(FleetSnapshot fleet) {
        return presenter.text(new CaptainReport(fleet, ReportWidth.standard(), Presence.presentSince(TestHome.START),
                null, null, null, null));
    }

    private static Worker stoppedOnAnError(Task task) {
        return workerOn(task).promptSubmitted(FIRST_DAY).stoppedOnAnError(new ErrorStop(FIRST_DAY, "overloaded"));
    }

    private static Worker workerOn(Task task) {
        return Worker.launched(WorkerId.first(task.id()), UUID.randomUUID(), CategoryId.IMPLEMENTATION, new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH),
                new WorkerWindow("edi", 1L, FIRST_DAY, "@1", 2L), new WorkerLaunch(LaunchKind.DISPATCH, FIRST_DAY, new BootId("boot"), LoginName.DEFAULT));
    }

    private static Task filed(String item, int daysLater) {
        return Task.queued(new TaskId(item), new Intake(TaskKind.SHIP, "Stow the " + item, List.of(new ProjectName("harness")), null, null, List.of(), null, null),
                "", FIRST_DAY.plus(daysLater, ChronoUnit.DAYS));
    }

    private static FleetSnapshot snapshot(WaitingOnTheCaptain waiting, List<OngoingTask> ongoing, List<ChangingRequest> changing,
            List<FinishingTask> finishing, List<ParkedTask> parked, List<Task> queued, List<LandedTask> landed, List<PlanStandings> plans) {
        return new FleetSnapshot(waiting, ongoing, changing, finishing, parked, queued, landed, plans, PresenterFixtures.AT, Map.of(), 0, UpdateWorth.nothing());
    }
}
