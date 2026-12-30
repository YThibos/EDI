package io.github.ythibos.edi.invariant;

import static io.github.ythibos.edi.testing.Cards.card;
import static io.github.ythibos.edi.testing.Intakes.captainItem;
import static io.github.ythibos.edi.testing.Intakes.ship;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.ythibos.edi.application.brief.WorkerBriefs;
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.board.BoardCard;
import io.github.ythibos.edi.domain.board.BoardFeedback;
import io.github.ythibos.edi.domain.board.BoardPrompt;
import io.github.ythibos.edi.domain.board.BoardRound;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.Decision;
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
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.CleanupRefused;
import io.github.ythibos.edi.domain.landing.AfterTheMergedHead;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.TurnEnd;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.StageTrigger.RequestMerged;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.voice.CaptainVoice;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.BriefFixtures;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.Handovers;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;
import io.github.ythibos.edi.web.report.CaptainReport;
import io.github.ythibos.edi.web.report.ReportWidth;

@DisplayName("4.4 Decisions and reporting")
class DecisionsAndReportingTest {

    private static final int MIGRATED_DECISION_SEQUENCE = 57;
    private static final int GOLDEN_REPORTS_LINTED = 16;
    private static final int FIXED_KINDS_LINTED = 5;

    @TempDir
    private Path directory;

    @Nested
    @DisplayName("I-18 A decision number is assigned once, never reused")
    class DecisionsAreDurableAndNumbered {

        @Test
        @Tag("adapter")
        @DisplayName("AT-18 assigning, re-holding, closing, archiving and assigning again yields strictly increasing D numbers from the migrated sequence")
        void decisionNumbersStrictlyIncrease() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            home.addTask().add(captainItem("lamp-choice", "Choose the lamp"), Actor.PRIMARY);
            home.addTask().add(ship("lamp-fitting", "Fit the lamp"), Actor.PRIMARY);
            home.addTask().add(captainItem("paint-choice", "Choose the paint"), Actor.PRIMARY);

            DecisionNumber assigned = raise(home, "lamp-choice", "Which lamp?");
            DecisionNumber reheld = raiseAgain(home, assigned, "Which lamp, now that oil is scarce?");
            answer(home, assigned);
            DecisionNumber afterArchiving = raise(home, "lamp-fitting", "Fit it today?");
            assertThatThrownBy(() -> raise(home, "lamp-choice", "Which lamp, once more?")).isInstanceOf(Refusal.class);
            DecisionNumber afterARefusal = raise(home, "paint-choice", "Which paint?");
            answer(home, afterArchiving);
            DecisionNumber reraisedAfterClosing = raise(home, "lamp-fitting", "Fit it tomorrow instead?");

            assertThat(assigned).isEqualTo(new DecisionNumber(58));
            assertThat(reheld).isEqualTo(assigned);
            assertThat(home.tasks().get(new TaskId("lamp-choice")).state()).isEqualTo(TaskState.DONE);
            assertThat(afterArchiving).isEqualTo(new DecisionNumber(59));
            assertThat(afterARefusal).isEqualTo(new DecisionNumber(60));
            assertThat(reraisedAfterClosing).isEqualTo(new DecisionNumber(61));
            assertThat(home.decisions().get(afterArchiving).card().title()).isEqualTo("Fit it today?");
            assertThat(home.decisions().get(afterArchiving).isOpen()).isFalse();
            assertThat(home.decisions().all()).extracting(decision -> decision.number().value()).containsExactly(58, 59, 60, 61);
        }
    }

    @Nested
    @DisplayName("I-19 Every open decision is on the sitrep until answered")
    class EverythingThatWaitsOnTheCaptainAppears {

        private static final String REQUEST = "https://github.com/example-owner/harness/pull/7";

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a decision the later turns never mention still renders in the report")
        void anOpenDecisionRendersWhileLaterTurnsNeverMentionIt() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            home.addTask().add(captainItem("lamp-choice", "Choose the lamp"), Actor.PRIMARY);
            DecisionNumber open = raise(home, "lamp-choice", "Which lamp?");

            turnsThatNeverMentionTheDecision(home);

            String report = captainReport(home);
            assertThat(report).contains("║  " + open + "   Which lamp?", "║        (A)  The simple way", "║        » Recommended: A - it is enough");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a decision on a blocked task is counted in the decision zone of the report and the console while its task stays parked")
        void aDecisionOnABlockedTaskStaysInTheDecisionZone() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            home.addTask().add(ship("refuse-cleanup", "Refuse the cleanup"), Actor.PRIMARY);
            home.addTask().add(Intakes.shipBlockedBy("plan-timesheet", "Plan the timesheet", "refuse-cleanup"), Actor.PRIMARY);

            DecisionNumber blocked = raise(home, "plan-timesheet", "Book on which ticket?");

            assertThat(captainReport(home)).contains("╔══ NEEDS YOUR DECISION ══ 1 open ══", "║  " + blocked + "   Book on which ticket?",
                    "CHARTED NEXT  (2)", "• " + blocked + " Book on which ticket? - blocked by Refuse the cleanup").doesNotContain("nothing open");
            assertThat(consoleSitrep(home).decisions()).extracting(ConsoleSitrep.Card::number).containsExactly(blocked.toString());
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 dropping or finishing a task takes it out of every other task's blocked-by, so nothing shows blocked by a dropped task")
        void aClosedTaskBlocksNobody() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            home.addTask().add(ship("refuse-cleanup", "Refuse the cleanup"), Actor.PRIMARY);
            home.addTask().add(captainItem("choose-drill", "Choose the drill"), Actor.PRIMARY);
            home.addTask().add(Intakes.shipBlockedBy("plan-timesheet", "Plan the timesheet", "refuse-cleanup", "choose-drill"), Actor.PRIMARY);
            DecisionNumber drill = raise(home, "choose-drill", "Which drill?");
            DecisionNumber timesheet = raise(home, "plan-timesheet", "Book on which ticket?");

            home.dropTask().drop(TaskReference.parse("refuse-cleanup"), false, captainSays(home, "Drop the cleanup drill.", "refuse-cleanup"), Actor.PRIMARY);
            TaskId stillWaitingFor = home.tasks().get(new TaskId("plan-timesheet")).intake().blockedBy().getFirst();
            answer(home, drill);

            assertThat(stillWaitingFor).isEqualTo(new TaskId("choose-drill"));
            assertThat(home.tasks().get(new TaskId("plan-timesheet")).intake().blockedBy()).isEmpty();
            assertThat(captainReport(home)).contains("║  " + timesheet + "   Book on which ticket?").doesNotContain("blocked by");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a research board with unanswered questions waits in the decision zone with its link and count until a round answers it,"
                + " and again when a new round is posted")
        void aBoardWithQuestionsWaitsOnTheCaptain() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker scout = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-4"), CategoryId.RESEARCH);
            Path board = Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(scout.id().task())).resolve("board.html"), "<!doctype html>\n");
            home.boardHost().holdsTheNextPollOpen();

            Board armed = home.armBoard().arm(scout.id(), TaskReference.parse("survey-lamps"), board, BoardRounds.asking(3));
            String posted = captainReport(home);
            List<ConsoleSitrep.Board> postedOnTheConsole = consoleSitrep(home).boards();
            home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(typed("Brass, and keep the oil lamp.")), false));
            String answered = captainReport(home);
            home.armBoard().arm(scout.id(), TaskReference.parse("survey-lamps"), board, BoardRounds.asking(1));
            String postedAgain = captainReport(home);

            String waiting = "║  Research waiting for your answers: Work on survey-lamps, 3 questions waiting at " + BoardRounds.LINK + "\n";
            assertThat(posted).contains("NEEDS YOUR DECISION ══ 1 open", waiting);
            assertThat(postedOnTheConsole).containsExactly(new ConsoleSitrep.Board(armed.id().toString(), "survey-lamps", "Work on survey-lamps", List.of("harness"),
                    3, BoardRounds.LINK, List.of()));
            assertThat(answered).contains("nothing open").doesNotContain("║  Research waiting", "round answered");
            assertThat(postedAgain).contains("NEEDS YOUR DECISION ══ 1 open", "║  Research waiting for your answers: Work on survey-lamps, 1 question waiting at " + BoardRounds.LINK)
                    .doesNotContain("round answered");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a decision bound to a waiting board shows as one line under its board in the report, the console and the digest,"
                + " while a decision bound to no board keeps its full card")
        void aBoardBoundDecisionShowsAsOneLineUnderItsBoard() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            Worker scout = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-4"), CategoryId.RESEARCH);
            home.addTask().add(captainItem("paint-choice", "Choose the paint"), Actor.PRIMARY);
            DecisionNumber paint = raise(home, "paint-choice", "Which paint?");
            Path board = Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(scout.id().task())).resolve("board.html"), "<!doctype html>\n");
            home.boardHost().holdsTheNextPollOpen();

            home.armBoard().arm(scout.id(), TaskReference.parse("survey-lamps"), board,
                    new BoardRound(BoardRounds.LINK, 2, List.of(), new BoardCard("lamp", card("Which lamp?"))));
            DecisionNumber lamp = home.decisions().ofTask(new TaskId("survey-lamps")).orElseThrow().number();
            String report = captainReport(home);
            ConsoleSitrep console = consoleSitrep(home);

            assertThat(report).contains(
                    "NEEDS YOUR DECISION ══ 2 open",
                    "║  " + paint + "   Which paint?\n║\n║        Both work; one is simpler.\n",
                    "║  Research waiting for your answers: Work on survey-lamps, 2 questions waiting at " + BoardRounds.LINK + "\n║        " + lamp + "   Which lamp?\n║\n");
            assertThat(report.substring(report.indexOf("Research waiting"), report.indexOf("╚"))).doesNotContain("Both work", "(A)", "Recommended");
            assertThat(console.decisions()).extracting(ConsoleSitrep.Card::number).containsExactly(paint.toString());
            assertThat(console.boards()).singleElement().extracting(ConsoleSitrep.Board::decisions).asInstanceOf(InstanceOfAssertFactories.LIST)
                    .containsExactly(new ConsoleSitrep.BoardDecision(lamp.toString(), "Which lamp?"));
            assertThat(PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root())))
                    .contains("  " + paint + "  paint-choice  Which paint?\n  board  survey-lamps  2 questions at " + BoardRounds.LINK + "\n    " + lamp + "  survey-lamps  Which lamp?\n");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a board and every decision it binds wait on the captain as one, so two boards binding one decision each count two on every"
                + " surface")
        void aBoardAndTheDecisionsItBindsCountAsOne() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            armABoardWithItsCard(home, "survey-lamps", "Which lamp?");
            armABoardWithItsCard(home, "survey-horns", "Which horn?");

            ConsoleSitrep console = consoleSitrep(home);

            assertThat(captainReport(home)).contains("NEEDS YOUR DECISION ══ 2 open");
            assertThat(digestOf(home)).contains("Waiting on the captain (2)\n");
            assertThat(console.decisions()).isEmpty();
            assertThat(console.boards()).flatExtracting(ConsoleSitrep.Board::decisions).extracting(ConsoleSitrep.BoardDecision::title)
                    .containsExactly("Which lamp?", "Which horn?");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 the primary puts the new round of a board whose scout stopped before the captain, and a round that asks only bound decisions"
                + " lists them under the board")
        void thePrimaryPutsAStoppedScoutsBoardBeforeTheCaptain() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            Worker scout = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-4"), CategoryId.RESEARCH);
            DecisionNumber lamp = raise(home, "survey-lamps", "Which lamp?");
            Path board = Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(scout.id().task())).resolve("board.html"), "<!doctype html>\n");
            home.boardHost().holdsTheNextPollOpen();

            home.armBoard().arm(scout.id(), TaskReference.parse("survey-lamps"), board, BoardRounds.asking(0, lamp));
            String boundOnly = captainReport(home);
            String boundOnlyDigest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));
            home.workers().update(home.workers().get(scout.id()).orElseThrow().retired(TestHome.START));
            home.postBoardRound().post(board, BoardRounds.LINK, 2, Actor.PRIMARY);
            String posted = captainReport(home);

            assertThat(boundOnly).contains("NEEDS YOUR DECISION ══ 1 open",
                    "║  Research waiting for your answers: Work on survey-lamps, waiting at " + BoardRounds.LINK + "\n║        " + lamp + "   Which lamp?\n║\n");
            assertThat(boundOnly).doesNotContain("Both work", "(A)", "Recommended");
            assertThat(boundOnlyDigest).contains("Waiting on the captain (1)\n  board  survey-lamps  " + BoardRounds.LINK + "\n    " + lamp
                    + "  survey-lamps  Which lamp?\n");
            assertThat(posted).contains("NEEDS YOUR DECISION ══ 1 open",
                    "║  Research waiting for your answers: Work on survey-lamps, 2 questions waiting at " + BoardRounds.LINK + "\n║        " + lamp + "   Which lamp?\n║\n");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a worker's question waits on EDI, never on the captain, and the steer that settles it clears it once acknowledged")
        void aWorkersQuestionWaitsOnEdi() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            StatusKey reviewGate = new StatusKey("nm-01RUN-review");
            home.recordStatus().report(worker.id(), StatusState.NEEDS_DECISION, reviewGate, null, "Fix the review finding or skip it?");

            String report = captainReport(home);
            ConsoleSitrep.Ongoing asked = consoleSitrep(home).atWork().getFirst();
            home.steerWorker().steer(TaskReference.parse("fit-lamp"), "Fix it.", reviewGate, Actor.PRIMARY);
            ConsoleSitrep.Ongoing steered = consoleSitrep(home).atWork().getFirst();
            home.workerInbox().read(worker.id());
            home.workerInbox().acknowledge(worker.id(), 1);
            ConsoleSitrep.Ongoing settled = consoleSitrep(home).atWork().getFirst();
            String settledReport = captainReport(home);

            assertThat(report).contains("nothing open", "Waiting on EDI: Work on fit-lamp", "Asks, in the worker's words: \"Fix the review finding or skip it?\"")
                    .doesNotContain("Nothing waiting on you");
            assertThat(settledReport).contains("Nothing waiting on you").doesNotContain("Waiting on EDI");
            assertThat(asked).extracting(ConsoleSitrep.Ongoing::state, ConsoleSitrep.Ongoing::doing).containsExactly("with me", "I am settling a question");
            assertThat(steered.state()).isEqualTo("with me");
            assertThat(settled).extracting(ConsoleSitrep.Ongoing::state, ConsoleSitrep.Ongoing::doing).containsExactly("working", "back at work; I settled its question");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a request ready for the captain's review waits in the decision zone with its full address until he merges it")
        void aRequestReadyForReviewWaitsOnTheCaptain() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            home.deliveries().save(Delivery.of(worker.id().task(), request(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));
            home.workers().update(home.workers().get(worker.id()).orElseThrow().reported(new StatusReport(StatusState.DONE, null, null, "Fitted."), TestHome.START));
            Handovers.delivered(home, worker.id());

            String report = captainReport(home);
            List<ConsoleSitrep.Review> onTheConsole = consoleSitrep(home).reviews();
            home.deliveries().save(home.deliveries().of(worker.id().task()).orElseThrow().observed(request(MergeRequestState.MERGED), new BaseBranch("main"), TestHome.START));
            String merged = captainReport(home);

            assertThat(report).contains("NEEDS YOUR DECISION ══ 1 open", "║  Ready for your review: Work on fit-lamp - " + REQUEST + "\n");
            assertThat(onTheConsole).containsExactly(new ConsoleSitrep.Review("fit-lamp", "Work on fit-lamp", List.of("harness"), REQUEST, null,
                    new ConsoleSitrep.AfterLanding(List.of(), null), null));
            assertThat(merged).contains("nothing open").doesNotContain("Ready for your review");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a request that targets another branch than the base names that branch on every surface, and its merge is no landing:"
                + " the task reads as finishing, delivered, with the note that its request merged into that branch")
        void aStackedRequestNamesItsTargetUntilItLandsOnTheBase() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            home.deliveries().save(Delivery.of(worker.id().task(), request(MergeRequestState.OPEN, "slice/lamps"), new BaseBranch("main"), TestHome.START));
            home.workers().update(home.workers().get(worker.id()).orElseThrow().reported(new StatusReport(StatusState.DONE, null, null, "Fitted."), TestHome.START));
            Handovers.delivered(home, worker.id());

            String report = captainReport(home);
            String digest = digestOf(home);
            List<ConsoleSitrep.Review> onTheConsole = consoleSitrep(home).reviews();
            home.deliveries().save(home.deliveries().of(worker.id().task()).orElseThrow().observed(request(MergeRequestState.MERGED, "slice/lamps"),
                    new BaseBranch("main"), TestHome.START));
            String merged = captainReport(home).replaceAll("\n[║ ]*", " ");
            String mergedDigest = digestOf(home);
            ConsoleSitrep mergedOnTheConsole = consoleSitrep(home);

            String target = "(targets slice/lamps, not the base: merging it does not land the work)";
            assertThat(report.replaceAll("\n║ *", " ")).contains("Ready for your review: Work on fit-lamp - " + REQUEST + " " + target);
            assertThat(digest).contains("review  fit-lamp  " + REQUEST + "  targets slice/lamps, not the base: merging it does not land the work\n");
            assertThat(onTheConsole).extracting(ConsoleSitrep.Review::stackedOn).containsExactly("slice/lamps");
            String mergedElsewhere = "its request merged into slice/lamps, so the work did not land through its own request;"
                    + " once slice/lamps lands on the base and its worker is stopped, edi cleanup fit-lamp retires it";
            assertThat(merged).doesNotContain("Ready for your review");
            assertThat(between(merged, "AT WORK", "STANDING STILL")).doesNotContain("fit-lamp");
            assertThat(from(merged, "STANDING STILL")).contains("Work on fit-lamp - delivered: " + mergedElsewhere + " - waits on nobody");
            assertThat(mergedDigest).contains("Standing still (1)\n  delivered  fit-lamp  " + mergedElsewhere + "  waits on nobody for under an hour\n");
            assertThat(mergedOnTheConsole.atWork()).isEmpty();
            assertThat(mergedOnTheConsole.standingStill()).singleElement().satisfies(finishing -> {
                assertThat(finishing.state()).isEqualTo("delivered");
                assertThat(finishing.note()).isEqualTo(mergedElsewhere);
                assertThat(finishing.notLanded()).isNull();
            });
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 an ongoing task whose open request targets another branch than the base names that branch before its done")
        void anOngoingTaskNamesTheTargetOfItsOpenStackedRequest() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            home.deliveries().save(Delivery.of(worker.id().task(), request(MergeRequestState.OPEN, "slice/lamps"), new BaseBranch("main"), TestHome.START));
            home.pipelineRuns().save(worker.id().task(), new PipelineRun("01RUN", "running", "review", false, "abc123", REQUEST, false), TestHome.START);

            String report = captainReport(home);
            ConsoleSitrep onTheConsole = consoleSitrep(home);

            String target = "targets slice/lamps, not the base: merging it does not land the work";
            assertThat(onTheConsole.reviews()).isEmpty();
            assertThat(report.replaceAll("\n║ *", " ")).contains("Work on fit-lamp: " + target).doesNotContain("Ready for your review");
            assertThat(onTheConsole.atWork()).extracting(ConsoleSitrep.Ongoing::doing).containsExactly("pipeline review - " + target);
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a request marked ready whose pipeline runs again or whose steer waits unacknowledged after its done reads as ongoing,"
                + " coming back to the captain with the reason until its worker reports done again")
        void aRequestChangingAgainAfterItsDoneReadsAsOngoing() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            home.deliveries().save(Delivery.of(worker.id().task(), request(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));
            home.workers().update(home.workers().get(worker.id()).orElseThrow().reported(new StatusReport(StatusState.DONE, null, null, "Fitted."), TestHome.START));
            Handovers.delivered(home, worker.id());
            home.pipelineRuns().save(worker.id().task(), new PipelineRun("01RUN", "running", "review", false, "abc123", REQUEST, false), TestHome.START);
            home.steerWorker().steer(TaskReference.parse("fit-lamp"), "Amend the record too.", null, Actor.PRIMARY);

            String report = captainReport(home);
            ConsoleSitrep onTheConsole = consoleSitrep(home);
            String digest = digestOf(home);
            home.pipelineRuns().save(worker.id().task(), new PipelineRun("01RUN", "completed", null, false, "abc123", REQUEST, false), TestHome.START);
            home.workerInbox().acknowledge(worker.id(), 1);
            String acknowledged = captainReport(home);
            Handovers.delivered(home, worker.id());
            String settled = captainReport(home);

            String why = "a steer was sent; its pipeline is still at work in its review step; steer 1 not acknowledged";
            assertThat(report).contains("nothing open").doesNotContain("Ready for your review").doesNotContain("hold the merge");
            assertThat(fromTheAtWorkSection(report)).contains("Work on fit-lamp").contains("changing, back to you when it is ready");
            assertThat(digest).contains("Waiting on the captain (0)\n")
                    .contains("At work (1)\n  changing  fit-lamp  " + REQUEST + "  " + why + "\n");
            assertThat(onTheConsole.reviews()).isEmpty();
            assertThat(onTheConsole.atWork()).singleElement()
                    .satisfies(ongoing -> assertThat(ongoing.comingBack()).isEqualTo(why));
            assertThat(acknowledged).doesNotContain("Ready for your review").contains("changing, back to you when it is ready (a steer was sent)");
            assertThat(settled).contains("║  Ready for your review: Work on fit-lamp - " + REQUEST + "\n").doesNotContain("Changing");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 a finished request whose pipeline only watches its passed checks for the merge reads as ready on every surface,"
                + " and as changing again once the watch's checks stop passing")
        void aRequestWhosePipelineOnlyWatchesPassedChecksShowsAsReady() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            home.deliveries().save(Delivery.of(worker.id().task(), request(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));
            home.workers().update(home.workers().get(worker.id()).orElseThrow().reported(new StatusReport(StatusState.DONE, null, null, "Fitted."), TestHome.START));
            Handovers.delivered(home, worker.id());
            PipelineRun watching = new PipelineRun("01RUN", "running", "ci", false, "abc123", REQUEST, true);
            home.pipelineRuns().save(worker.id().task(), watching, TestHome.START);
            Handovers.observedOnTheForge(home, worker.id().task());

            String report = captainReport(home);
            ConsoleSitrep onTheConsole = consoleSitrep(home);
            String digest = digestOf(home);
            home.pipelineRuns().save(worker.id().task(), watching.withChecksPassed(false), TestHome.START);
            Handovers.observedOnTheForge(home, worker.id().task());
            String fixing = captainReport(home);
            ConsoleSitrep fixingOnTheConsole = consoleSitrep(home);
            String fixingDigest = digestOf(home);

            String ready = "Ready for your review: Work on fit-lamp - " + REQUEST;
            assertThat(report).contains("║  " + ready + "\n").doesNotContain("changing, back to you");
            assertThat(onTheConsole.atWork()).isEmpty();
            assertThat(onTheConsole.standingStill()).isEmpty();
            assertThat(onTheConsole.reviews()).extracting(ConsoleSitrep.Review::url).containsExactly(REQUEST);
            assertThat(digest).contains("  review  fit-lamp  " + REQUEST + "\n").contains("At work (0)\n");
            assertThat(fixing).doesNotContain("Ready for your review").contains("changing, back to you when it is ready (its checks are not green yet)");
            assertThat(fixingOnTheConsole.reviews()).isEmpty();
            assertThat(fixingOnTheConsole.atWork()).extracting(ConsoleSitrep.Ongoing::comingBack).containsExactly("its checks are not green yet");
            assertThat(fixingDigest).contains("changing  fit-lamp  " + REQUEST + "  its checks are not green yet\n");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-19 the console, edi sitrep and the digest list the same tasks in the same groups, read from each task's stage:"
                + " running work at work, a ready request for review, a delivered scout's report as research done, a merge that did not land"
                + " standing still in red, and a wait on someone outside with whom it waits on")
        void everySurfaceListsTheSameTasksInTheSameZones() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("tune-horn", "harness", "HRN-2"), CategoryId.IMPLEMENTATION);
            Worker lamp = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            home.deliveries().save(Delivery.of(lamp.id().task(), request(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));
            reportDone(home, lamp);
            Worker survey = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-4"),
                    CategoryId.RESEARCH);
            reportDone(home, survey);
            Worker mast = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("paint-mast", "harness", "HRN-5"), CategoryId.IMPLEMENTATION);
            home.inOneTransaction(() -> home.taskStages().moved(home.tasks().get(mast.id().task()),
                    new RequestMerged("def456", AfterTheMergedHead.lackedByTheBase(List.of(new BranchCommit("b30e15a9f1c2d3e4", "Varnish the mast", false)))), Actor.CORE, TestHome.START));
            String refusal = "commit b30e15a9f1c2 the worker's words: \"Varnish the mast\" is not in origin/main";
            home.events().record(new CleanupRefused(mast.id().task(), List.of(refusal)), Actor.CORE, TestHome.START);
            home.storing(List.of(WorkerFixtures.queuedShip("order-lens", "harness", "HRN-6")));
            home.holdTask().holdOnSomeoneOutside(new TaskReference.ById(new TaskId("order-lens")), "the harbour board", "the permit for the new lens",
                    Actor.PRIMARY);

            String report = captainReport(home).replaceAll("\n[║ ]*", " ");
            ConsoleSitrep onTheConsole = consoleSitrep(home);
            String digest = digestOf(home);

            String notLanded = "its cleanup found work that has not landed: " + refusal;
            assertThat(between(report, "", "AT WORK")).contains("Ready for your review: Work on fit-lamp - " + REQUEST)
                    .doesNotContain("tune-horn").doesNotContain("survey-lamps").doesNotContain("paint-mast");
            assertThat(between(report, "AT WORK", "STANDING STILL")).contains("Work on tune-horn")
                    .doesNotContain("fit-lamp").doesNotContain("survey-lamps").doesNotContain("paint-mast");
            assertThat(between(report, "WAITING ON OTHERS", "STANDING STILL"))
                    .contains("Work on order-lens - waits on the harbour board for under an hour: the permit for the new lens");
            assertThat(between(report, "STANDING STILL", "RESEARCH DONE")).contains("Work on paint-mast - not landed: " + notLanded + " - waits on nobody")
                    .doesNotContain("fit-lamp").doesNotContain("tune-horn").doesNotContain("survey-lamps");
            assertThat(from(report, "RESEARCH DONE")).contains("Work on survey-lamps - promote its plan, or retire it")
                    .doesNotContain("fit-lamp").doesNotContain("tune-horn").doesNotContain("paint-mast");
            assertThat(onTheConsole.reviews()).extracting(ConsoleSitrep.Review::task).containsExactly("fit-lamp");
            assertThat(onTheConsole.atWork()).extracting(ConsoleSitrep.Ongoing::task).containsExactly("tune-horn");
            assertThat(onTheConsole.standingStill()).extracting(ConsoleSitrep.StandingStill::task, ConsoleSitrep.StandingStill::state,
                    ConsoleSitrep.StandingStill::notLanded).containsExactly(tuple("paint-mast", "not landed", notLanded));
            assertThat(onTheConsole.waitingOnOthers()).singleElement().satisfies(lens -> {
                assertThat(lens.task()).isEqualTo("order-lens");
                assertThat(lens.waitsOn()).isEqualTo(new ConsoleSitrep.WaitsOnShown("outside", "the harbour board", TestHome.START, false));
            });
            assertThat(onTheConsole.charted()).extracting(ConsoleSitrep.Charted::task).doesNotContain("order-lens");
            assertThat(onTheConsole.researchDone()).extracting(ConsoleSitrep.ResearchDone::task, ConsoleSitrep.ResearchDone::nextStep)
                    .containsExactly(tuple("survey-lamps", "promote its plan, or retire it"));
            assertThat(digest).contains("Waiting on the captain (1)\n  review  fit-lamp  " + REQUEST + "\n")
                    .contains("At work (1)\n  working  tune-horn\n")
                    .contains("Standing still (1)\n  not landed  paint-mast  " + notLanded + "  waits on nobody for under an hour\n")
                    .contains("Research done (1)\n  survey-lamps  promote its plan, or retire it\n")
                    .contains("Waiting on others (1)\n  order-lens  waits on the harbour board for under an hour  the permit for the new lens\n");
        }

        @Test
        @DisplayName("AT-19 a request whose base moved under it is changing again on every surface, under ongoing with its reason, and nowhere else")
        void aRequestWhoseBaseMovedShowsAsChangingUnderOngoingOnEverySurface() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker lamp = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            home.deliveries().save(Delivery.of(lamp.id().task(), request(MergeRequestState.OPEN), new BaseBranch("main"), TestHome.START));
            reportDone(home, lamp);
            home.inOneTransaction(() -> home.steerWorker().baseMovedUnder(lamp.id().task(), WorkKey.parse("HRN-3"), anotherRequestMergedIntoMain(), Actor.CORE, TestHome.START));

            String report = captainReport(home).replaceAll("\n[║ ]*", " ");
            ConsoleSitrep onTheConsole = consoleSitrep(home);
            String digest = digestOf(home);

            String why = "its base moved; steer 1 not acknowledged";
            assertThat(from(report, "STANDING STILL")).contains("Work on fit-lamp - changing, back to you when it is ready (" + why + ") - " + REQUEST
                    + " - waits on nobody");
            assertThat(between(report, "", "STANDING STILL")).doesNotContain("fit-lamp");
            assertThat(onTheConsole.reviews()).isEmpty();
            assertThat(onTheConsole.atWork()).isEmpty();
            assertThat(onTheConsole.standingStill()).extracting(ConsoleSitrep.StandingStill::task, ConsoleSitrep.StandingStill::state,
                    ConsoleSitrep.StandingStill::comingBack).containsExactly(tuple("fit-lamp", "changing", why));
            assertThat(digest).contains("Waiting on the captain (0)\n").contains("At work (0)\n")
                    .contains("Standing still (1)\n  changing  fit-lamp  " + REQUEST + "  " + why + "  waits on nobody for under an hour\n");
        }

        @Test
        @DisplayName("AT-19 a task whose worker stopped on an error and one whose worker paused stand still on every surface, and the report names the failure")
        void aFailedAndAPausedWorkerStandStillOnEverySurface() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            Worker lamp = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            Worker horn = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("tune-horn", "harness", "HRN-4"), CategoryId.IMPLEMENTATION);
            home.workers().update(home.workers().latestOf(lamp.id().task()).orElseThrow().stoppedOnAnError(new ErrorStop(home.clock().now(), "overloaded")));
            home.recordStatus().report(horn.id(), StatusState.PAUSED, null, home.clock().now().plus(Duration.ofDays(3)), "Waiting for the pipeline run.");
            home.clock().advance(Duration.ofDays(2));

            String report = captainReport(home).replaceAll("\n[║ ]*", " ");
            ConsoleSitrep onTheConsole = consoleSitrep(home);
            String digest = digestOf(home);

            assertThat(between(report, "", "AT WORK")).contains("Failed, needs EDI: Work on fit-lamp - its worker stopped on an error");
            assertThat(between(report, "AT WORK", "STANDING STILL")).doesNotContain("fit-lamp").doesNotContain("tune-horn");
            assertThat(from(report, "STANDING STILL")).contains("STANDING STILL  (2)").contains("Work on fit-lamp - waits on nobody")
                    .contains("Work on tune-horn - waits on nobody");
            assertThat(onTheConsole.atWork()).isEmpty();
            assertThat(onTheConsole.standingStill()).extracting(ConsoleSitrep.StandingStill::task).containsExactlyInAnyOrder("fit-lamp", "tune-horn");
            assertThat(digest).contains("At work (0)\n").contains("Standing still (2)\n");
            assertThat(digest.substring(digest.indexOf("Standing still (2)"))).contains("  working  fit-lamp  waits on nobody")
                    .contains("  working  tune-horn  waits on nobody");
        }

        private static MergeRequestView anotherRequestMergedIntoMain() {
            MergeRequestAddress address = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 9);
            return new MergeRequestView(address, MergeRequestState.MERGED, false, "feature/HRN-9", "main", "fed987", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, "fed987", TestHome.START);
        }

        private static void reportDone(TestHome home, Worker worker) {
            home.workers().update(home.workers().get(worker.id()).orElseThrow().reported(new StatusReport(StatusState.DONE, null, null, "Done."), TestHome.START));
            Handovers.delivered(home, worker.id());
        }

        private static String between(String report, String from, String to) {
            return report.substring(report.indexOf(from), report.indexOf(to));
        }

        private static String from(String report, String section) {
            return report.substring(report.indexOf(section));
        }

        private void turnsThatNeverMentionTheDecision(TestHome home) {
            home.addTask().add(ship("lamp-fitting", "Fit the lamp"), Actor.PRIMARY);
            home.clock().advance(Duration.ofHours(1));
            home.noteTask().note(new TaskReference.ById(new TaskId("lamp-fitting")), "The ladder is ready.", Actor.PRIMARY);
            home.clock().advance(Duration.ofDays(1));
            home.addTask().add(captainItem("paint-choice", "Choose the paint"), Actor.PRIMARY);
            raise(home, "paint-choice", "Which paint?");
            answer(home, new DecisionNumber(59));
        }

        private static String digestOf(TestHome home) {
            return PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));
        }

        private static MergeRequestView request(MergeRequestState state) {
            return request(state, "main");
        }

        private static MergeRequestView request(MergeRequestState state, String target) {
            MergeRequestAddress address = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);
            boolean merged = state == MergeRequestState.MERGED;
            return new MergeRequestView(address, state, false, "feature/HRN-3", target, "abc123", HeadChecks.UNDECIDED, Mergeability.UNDECIDED, merged ? "def456" : null, merged ? TestHome.START : null);
        }

        private static CallingSession captainSays(TestHome home, String words, String task) {
            UUID session = UUID.randomUUID();
            home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
            home.primaryHooks().promptSubmitted(session, PromptId.UNNAMED, words, null);
            CallingSession calling = new CallingSession(session);
            home.captainsWord().record(calling, new Citation.Verbatim(words), TaskReference.parse(task), null, null, Actor.PRIMARY);
            return calling;
        }

        private static BoardPrompt typed(String words) {
            return new BoardPrompt("", "message", "Freeform message", words, "", Map.of(), List.of());
        }
    }

    @Nested
    @DisplayName("I-20 Record the captain's answer verbatim, with its interpretation")
    class AnswersAreRecordedVerbatim {

        private static final String VERBATIM = "  D58, A -- but keep the oil lamp\nin the store for a winter. ";

        @Test
        @Tag("adapter")
        @DisplayName("AT-20 answering stores the exact text, the option key and the interpretation, and the decision leaves the report")
        void answeringStoresTheVerbatimAnswer() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            home.addTask().add(captainItem("lamp-choice", "Choose the lamp"), Actor.PRIMARY);
            DecisionNumber number = raise(home, "lamp-choice", "Which lamp?");
            home.clock().advance(Duration.ofMinutes(5));

            home.answerDecision().answer(new TaskReference.ByDecision(number),
                    new GivenAnswer(VERBATIM, new OptionKey('A'), "Fit the simple lamp; the oil lamp stays in the store.", AnswerChannel.CHAT),
                    Actor.PRIMARY);

            CaptainAnswer recorded = home.decisions().get(number).answer();
            assertThat(recorded.verbatim()).isEqualTo(VERBATIM);
            assertThat(recorded.option()).isEqualTo(new OptionKey('A'));
            assertThat(recorded.interpretation()).isEqualTo("Fit the simple lamp; the oil lamp stays in the store.");
            assertThat(recorded.answeredAt()).isEqualTo(TestHome.START.plus(Duration.ofMinutes(5)));
            assertThat(home.decisionList().open().decisions()).isEmpty();
            String report = captainReport(home);
            assertThat(onlyTheDecisionZoneOf(report)).doesNotContain(number.toString(), "Which lamp?").contains("nothing open");
            assertThat(report).doesNotContain("DEALT WITH", number + " Which lamp?");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-20 an answer given in the EDI console lands verbatim, as the captain's own word, and wakes the primary")
        void anAnswerGivenInTheConsoleLandsVerbatim() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY).continuingDecisionsFrom(MIGRATED_DECISION_SEQUENCE);
            home.addTask().add(captainItem("lamp-choice", "Choose the lamp"), Actor.PRIMARY);
            DecisionNumber number = raise(home, "lamp-choice", "Which lamp?");

            home.answerDecision().answer(new TaskReference.ByDecision(number), new GivenAnswer(VERBATIM, new OptionKey('A'), "", AnswerChannel.CONSOLE),
                    Actor.CAPTAIN);

            CaptainAnswer recorded = home.decisions().get(number).answer();
            assertThat(recorded.verbatim()).isEqualTo(VERBATIM);
            assertThat(recorded.channel()).isEqualTo(AnswerChannel.CONSOLE);
            assertThat(home.jdbc().sql("select actor from event where type = 'DecisionAnswered'").query(String.class).single()).isEqualTo("captain");
            assertThat(home.wakes().unacknowledged()).extracting(queued -> queued.wake().kind()).containsExactly(WakeKind.DECISION_ANSWERED);
            assertThat(onlyTheDecisionZoneOf(captainReport(home))).doesNotContain(number.toString()).contains("nothing open");
        }
    }

    @Nested
    @DisplayName("I-21 A reply says what the turn changed and what it needs")
    class TheReplyCarriesTheTurn {

        @Test
        @DisplayName("AT-21 the primary's Stop hook adds no report to a turn that raised a decision, so the reply is the turn's only word")
        void theStopHookAddsNoReport() throws IOException {
            TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
            UUID primary = UUID.randomUUID();
            home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
            home.primaryHooks().promptSubmitted(primary, PromptId.UNNAMED, "Queue the brass lamp.", null);
            home.addTask().add(ship("fit-lamp", "Fit the brass lamp"), Actor.PRIMARY);
            home.raiseDecision().raise(TaskReference.parse("fit-lamp"), card("Which lamp?"), Actor.PRIMARY);

            assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, new Reply("The lamp burns.")).end()).isEqualTo(TurnEnd.ENDS);
        }
    }

    @Nested
    @DisplayName("I-22 Talk in outcomes, with internal labels translated")
    class TalkInOutcomes {

        @Test
        @DisplayName("AT-22 the lint finds every internal label and passes a quoted name, a path and a link")
        void theLintRejectsTheInternalLabelList() {
            assertThat(CaptainVoice.INTERNAL_LABELS).allSatisfy(label -> assertThat(CaptainVoice.internalLabelsIn("The " + label.label() + " is ready."))
                    .as(label.label()).contains(label));
            assertThat(CaptainVoice.internalLabelsIn("The `worktree` at /home/example/worktrees/lamp, \"Fix the worktree\" and https://example.org/wake"))
                    .isEmpty();
            assertThatThrownBy(() -> CaptainVoice.requireOutcomes("A decision card", "Discard the worktree of the lamp?"))
                    .isInstanceOf(Refusal.class)
                    .hasMessage("A decision card speaks to the captain in outcomes: say \"isolated copy\" instead of \"worktree\", or quote a name in"
                            + " double quotes when it is one (I-22).");
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("io.github.ythibos.edi.invariant.CaptainFacingStrings#everyKindEdiGenerates")
        @Tag("adapter")
        @DisplayName("AT-22 a lint over captain-facing strings rejects the internal-label list")
        void captainFacingStringsCarryNoInternalLabels(CaptainFacingStrings.GeneratedStrings kind) throws IOException {
            List<String> generated = kind.in(directory);

            assertThat(generated).isNotEmpty()
                    .allSatisfy(text -> assertThat(CaptainVoice.internalLabelsIn(text)).as(text).isEmpty());
        }

        @Test
        @DisplayName("AT-22 the persona check finds EDI named in the third person in a message template, and passes a work key, a command and quoted text")
        void thePersonaCheckFindsEdiInTheThirdPerson() {
            assertThat(thirdPersonIn("case DECISION_RAISED -> wake.task() + \": EDI raised \" + wake.detail() + \"; put it before the captain.\";"))
                    .containsExactly("EDI raised");
            assertThat(thirdPersonIn("case DECISION_RAISED -> wake.task() + \": You raised \" + wake.detail() + \"; put it before the captain.\";"))
                    .isEmpty();
            assertThat(thirdPersonIn("return \"EDI-74 merged; run edi sitrep, or `edi sitrep`, as \\\"EDI raised D43\\\" says.\";")).isEmpty();
        }

        @Test
        @DisplayName("AT-22 no message template the primary or the captain reads names EDI in the third person")
        void messageTemplatesSpeakAsEdi() {
            assertThat(MessageTemplates.readByThePrimaryOrTheCaptain()).isNotEmpty()
                    .filteredOn(template -> !ThirdPersonSelf.in(template.text()).isEmpty())
                    .isEmpty();
        }

        @Test
        @DisplayName("AT-22 the lint covers every golden report and every fixed kind of captain-facing string")
        void theLintCoversEveryKindEdiGenerates() {
            assertThat(CaptainFacingStrings.everyKindEdiGenerates()).hasSizeGreaterThanOrEqualTo(GOLDEN_REPORTS_LINTED + FIXED_KINDS_LINTED);
        }
    }

    private static List<String> thirdPersonIn(String code) {
        return MessageTemplates.javaTemplatesIn("WakeDigestText.java", code).stream().flatMap(template -> ThirdPersonSelf.in(template.text()).stream()).toList();
    }

    private static String captainReport(TestHome home) {
        return PresenterFixtures.captainReportPresenter().text(new CaptainReport(home.fleetSnapshot().snapshot(), ReportWidth.standard(), Presence.presentSince(TestHome.START),
                null, null, null));
    }

    private static String onlyTheDecisionZoneOf(String report) {
        return report.substring(0, report.indexOf("╚"));
    }

    @Nested
    @DisplayName("I-40 A delivery says what it added beyond the item")
    class ADeliverySaysWhatItAddedBeyondTheItem {

        private static final TaskId LAMP = new TaskId("fit-lamp");
        private static final String NOTHING_AFTER_THE_MERGE = "## After the merge\n\nNothing.\n";

        @Test
        @DisplayName("AT-49 every ship's brief has an addition asked before it is built and names the statement beside the steps after the merge,"
                + " and a scout's brief does neither")
        void everyShipsBriefCarriesTheRuleOnAdditions() {
            WorkerBriefs briefs = new WorkerBriefs();

            assertThat(BriefFixtures.everyKindOfBrief().filter(facts -> facts.task().intake().kind() == TaskKind.SHIP).map(briefs::briefFor))
                    .isNotEmpty()
                    .allSatisfy(brief -> assertThat(brief).contains("- Nothing a person would see or use beyond the item",
                            "is built before you ask it with `needs-decision` and it is answered", "`## Added beyond the item` the single line `Nothing.`"));
            assertThat(briefs.briefFor(BriefFixtures.scout())).doesNotContain("beyond the item");
        }

        @Test
        @Tag("adapter")
        @DisplayName("AT-49 a ship's done is refused until its delivery note says what it added beyond the item, each addition naming a decision"
                + " answered on its task, while a question still open on an addition holds nothing")
        void aShipsDoneSaysWhatItAddedBeyondTheItem() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory).requiringDeliveryNotes();
            Worker worker = deliveredAsADraft(home);
            DecisionNumber open = raisedOnTheLamp(home);
            DecisionNumber answered = answered(home, raisedOnTheLamp(home));

            writeTheNote(home, NOTHING_AFTER_THE_MERGE);
            assertThatThrownBy(() -> done(home, worker)).isInstanceOf(Refusal.class).hasMessageContaining("has no `## Added beyond the item` section");

            writeTheNote(home, NOTHING_AFTER_THE_MERGE + "\n## Added beyond the item\n\n- " + open + ": a dimmer on the hall switch\n");
            assertThatThrownBy(() -> done(home, worker)).isInstanceOf(Refusal.class)
                    .hasMessageContaining("holds the line `- " + open + ": a dimmer on the hall switch`, whose " + open
                            + " is no answered decision of this task");

            writeTheNote(home, NOTHING_AFTER_THE_MERGE + "\n## Added beyond the item\n\n- " + answered + ": the lamp's colour on the hall page\n");
            done(home, worker);

            assertThat(home.deliveries().of(LAMP)).isPresent();
            assertThat(home.decisions().get(open).isOpen()).isTrue();
        }

        private Worker deliveredAsADraft(TestHome home) throws IOException {
            home.storing(List.of(WorkerFixtures.queuedShip(LAMP.value(), "harness", "HRN-3")));
            DispatchOutcome dispatched = home.dispatchTask().dispatch(new TaskReference.ById(LAMP),
                    new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null), CallingSession.UNNAMED, Actor.PRIMARY);
            FixtureRepository.at(dispatched.launched().worktree()).write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
            Worker worker = dispatched.launched().worker();
            WorkerFixtures.opensTheDraftOf(home, worker);
            return worker;
        }

        private static DecisionNumber raisedOnTheLamp(TestHome home) {
            DecisionNumber number = home.decisions().nextNumber();
            home.decisions().save(Decision.raised(number, LAMP, card("Add a dimmer to the lamp?"), home.clock().now()));
            return number;
        }

        private static DecisionNumber answered(TestHome home, DecisionNumber number) {
            CaptainAnswer answer = new CaptainAnswer("A", new OptionKey('A'), "", home.clock().now(), AnswerChannel.CHAT);
            home.decisions().save(home.decisions().get(number).answered(answer));
            return number;
        }

        private static void writeTheNote(TestHome home, String note) throws IOException {
            Path directoryOfTheTask = Files.createDirectories(home.workersRoot().taskDirectory(LAMP));
            Files.writeString(directoryOfTheTask.resolve("report.md"), note);
        }

        private static Worker done(TestHome home, Worker worker) {
            return home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "The lamp is fitted.");
        }
    }

    private static String fromTheAtWorkSection(String report) {
        return report.substring(report.indexOf("AT WORK"));
    }

    private static ConsoleSitrep consoleSitrep(TestHome home) {
        return PresenterFixtures.sitrepConsolePresenter().present(home.fleetSnapshot().snapshot(), TestHome.START, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT,
                Presence.presentSince(TestHome.START), SpeechState.off(TestHome.START), _ -> Map.of(), _ -> Map.of());
    }

    private static void armABoardWithItsCard(TestHome home, String task, String title) throws IOException {
        Worker scout = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queued(task, TaskKind.SCOUT, "harness", "HRN-4"), CategoryId.RESEARCH);
        Path board = Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(scout.id().task())).resolve("board.html"), "<!doctype html>\n");
        home.boardHost().holdsTheNextPollOpen();
        home.armBoard().arm(scout.id(), TaskReference.parse(task), board, new BoardRound(BoardRounds.LINK, 1, List.of(), new BoardCard("pick", card(title))));
    }

    private static DecisionNumber raise(TestHome home, String task, String title) {
        return home.raiseDecision().raise(new TaskReference.ById(new TaskId(task)), card(title), Actor.PRIMARY);
    }

    private static DecisionNumber raiseAgain(TestHome home, DecisionNumber number, String title) {
        return home.raiseDecision().raise(new TaskReference.ByDecision(number), card(title), Actor.PRIMARY);
    }

    private static void answer(TestHome home, DecisionNumber number) {
        home.answerDecision().answer(new TaskReference.ByDecision(number), new GivenAnswer(number + " A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);
    }
}
