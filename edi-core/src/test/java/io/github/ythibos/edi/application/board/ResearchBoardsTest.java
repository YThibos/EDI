package io.github.ythibos.edi.application.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.board.BoardAnswer;
import io.github.ythibos.edi.domain.board.BoardAttachment;
import io.github.ythibos.edi.domain.board.BoardBinding;
import io.github.ythibos.edi.domain.board.BoardCard;
import io.github.ythibos.edi.domain.board.BoardFeedback;
import io.github.ythibos.edi.domain.board.BoardPrompt;
import io.github.ythibos.edi.domain.board.BoardRound;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.project.ProjectKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.tracker.TicketDraft;
import io.github.ythibos.edi.domain.tracker.TicketProposal;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.FakeBoardHost;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

class ResearchBoardsTest {

    private static final TaskId SCOUT = new TaskId("lantern-research");
    private static final TaskId LAMP_CHOICE = new TaskId("choose-lamp");
    private static final int ROUNDS_UNTIL_THE_LISTENER_RESTARTS = 50;
    private static final Duration ROUND_PATIENCE = Duration.ofMillis(100);
    private static final String CLOSE_OUT = "close-out";
    private static final BoardCard CLOSE_OUT_CARD = new BoardCard(CLOSE_OUT, Cards.authorising("Close the lantern work out?", CaptainWordAct.PROMOTE));
    private static final String CLOSE_AS_OVERTAKEN = "Close it as overtaken: yes";

    @TempDir
    private Path directory;

    private TestHome home;
    private Worker scout;
    private Path boardFile;
    private DecisionNumber decision;

    @BeforeEach
    void prepareAScoutWithABoardAndADecision() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    base: main\n");
        scout = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queued(SCOUT.value(), TaskKind.SCOUT, "harness", "HRN-4"), CategoryId.RESEARCH);
        boardFile = Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(SCOUT)).resolve("board.html"), "<!doctype html>\n");
        home.storing(List.of(WorkerFixtures.queued(LAMP_CHOICE.value(), TaskKind.CAPTAIN, "harness", null)));
        decision = home.raiseDecision().raise(new TaskReference.ById(LAMP_CHOICE), Cards.card("Which lamp?"), Actor.PRIMARY);
    }

    @Test
    void armsABoardInItsTasksDirectoryAndStartsListeningToIt() throws InterruptedException, IOException {
        var polled = home.boardHost().expectPolls(1);

        Board armed = arm(boardFile, decision);

        FakeBoardHost.await(polled);
        assertThat(armed.bound()).containsExactly(decision);
        assertThat(armed.file()).isEqualTo(boardFile.toRealPath().toString());
        assertThat(home.boardHost().listeners()).first().isEqualTo("edi:lantern-research#" + armed.id());
        assertThat(home.eventTypesOf(SCOUT)).endsWith("BoardArmed");
    }

    @Test
    void letsThePrimaryPutANewRoundOfAListeningBoardBeforeTheCaptainWhenItsScoutCannotArmItAgain() {
        Board armed = armQuietly(boardFile, decision);
        home.workers().update(home.workers().get(scout.id()).orElseThrow().retired(TestHome.START));

        Board posted = home.postBoardRound().post(boardFile, "http://127.0.0.1:4387/session/9f8e7d", 2, Actor.PRIMARY);

        assertThat(posted.id()).isEqualTo(armed.id());
        assertThat(posted.waitsOnTheCaptain()).isTrue();
        assertThat(posted.openQuestions()).isEqualTo(2);
        assertThat(posted.link()).isEqualTo("http://127.0.0.1:4387/session/9f8e7d");
        assertThat(posted.bound()).containsExactly(decision);
        assertThat(home.eventTypesOf(SCOUT)).endsWith("BoardRoundPosted");
        assertThat(home.boards().get(armed.id())).contains(posted);
    }

    @Test
    void armsABoardWhoseSessionTheCaptainEndedAgainForThePrimaryWithItsOpenDecisionsOnceItsScoutsWorkerIsGone() throws InterruptedException,
            IOException {
        DecisionNumber shade = home.raiseDecision().raise(new TaskReference.ById(LAMP_CHOICE), Cards.card("Which shade?"), Actor.PRIMARY);
        var firstPoll = home.boardHost().expectPolls(1);
        Board ended = armQuietly(boardFile, decision, shade);
        FakeBoardHost.await(firstPoll);
        home.answerDecision().answer(new TaskReference.ByDecision(shade), new GivenAnswer(shade + " A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
        home.receiveBoardFeedback().receive(ended.id(), new BoardFeedback.Answered(List.of(typed("The board's buttons do nothing.")), true));
        home.runtime().closeEveryWindow();
        var pollAfterRearming = home.boardHost().expectPolls(1);

        Board armed = home.postBoardRound().post(boardFile, "http://127.0.0.1:4387/session/9f8e7d", 1, Actor.PRIMARY);

        FakeBoardHost.await(pollAfterRearming);
        assertThat(armed.id()).isNotEqualTo(ended.id());
        assertThat(armed.isListening()).isTrue();
        assertThat(armed.waitsOnTheCaptain()).isTrue();
        assertThat(armed.link()).isEqualTo("http://127.0.0.1:4387/session/9f8e7d");
        assertThat(armed.bound()).containsExactly(decision);
        assertThat(home.boards().listeningAt(boardFile.toRealPath().toString())).contains(armed);
        assertThat(home.boardHost().listeners()).contains(armed.listener());
        assertThat(home.eventTypesOf(SCOUT)).endsWith("BoardArmed");
    }

    @Test
    void leavesABoardWhoseSessionTheCaptainEndedToItsScoutWhileItsWorkerStillServes() throws IOException {
        Board ended = armQuietly(boardFile, decision);
        home.receiveBoardFeedback().receive(ended.id(), new BoardFeedback.ClosedEmpty());

        assertThatThrownBy(() -> home.postBoardRound().post(boardFile, BoardRounds.LINK, 1, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessage("The captain ended the session of the board " + boardFile.toRealPath() + ", and lantern-research#1 still serves"
                        + " lantern-research; it arms the board again with edi board arm.");
        assertThat(home.boards().listening()).isEmpty();
    }

    @Test
    void refusesARoundOnAFileWhereNoBoardListens() throws IOException {
        Path unarmed = Files.writeString(home.workersRoot().taskDirectory(SCOUT).resolve("other.html"), "<!doctype html>\n");

        assertThatThrownBy(() -> home.postBoardRound().post(unarmed, BoardRounds.LINK, 1, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessage("No research board listens at " + unarmed + "; its scout arms it with edi board arm.");
    }

    @Test
    void rebindsABoardThatIsArmedAgainInsteadOfListeningTwice() {
        Board first = arm(boardFile);

        Board again = arm(boardFile, decision);

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(home.boards().listening()).singleElement().extracting(Board::bound).isEqualTo(List.of(decision));
    }

    @Test
    void refusesABoardOutsideItsTaskOrForAnotherTaskOrAnAnsweredDecision() throws IOException {
        Path elsewhere = Files.writeString(directory.resolve("board.html"), "<!doctype html>\n");
        answerInChat();

        assertThatThrownBy(() -> arm(elsewhere)).isInstanceOf(Refusal.class).hasMessageContaining("lives in its task's directory");
        assertThatThrownBy(() -> arm(boardFile, decision)).isInstanceOf(Refusal.class)
                .hasMessage(decision + " is already answered; a board answers only open decisions.");
        assertThatThrownBy(() -> home.armBoard().arm(scout.id(), new TaskReference.ById(LAMP_CHOICE), boardFile, BoardRounds.binding()))
                .isInstanceOf(Refusal.class)
                .hasMessage("lantern-research#1 arms boards for its own task, lantern-research, not for choose-lamp.");
    }

    @Test
    void handsTheBoardHostOnlyABoardInsideItsTasksDirectory() throws IOException, InterruptedException {
        Path outside = Files.writeString(directory.resolve("outside.html"), "<!doctype html>\n");
        Path linked = Files.createSymbolicLink(home.workersRoot().taskDirectory(SCOUT).resolve("linked.html"), outside);
        var polled = home.boardHost().expectPolls(1);

        assertThatThrownBy(() -> arm(linked)).isInstanceOf(Refusal.class).hasMessageContaining("lives in its task's directory");
        arm(boardFile, decision);
        FakeBoardHost.await(polled);

        assertThat(home.boardHost().boards()).isNotEmpty()
                .allSatisfy(board -> assertThat(board).startsWith(home.workersRoot().taskDirectory(SCOUT).toRealPath()));
    }

    @Test
    void refusesToArmABoardThatNamesAnOpenDecisionItDoesNotBind() throws IOException {
        Files.writeString(boardFile, "<!doctype html>\n<form data-lavish-question=\"close\"><p>Close " + decision + " as overtaken?</p></form>\n");

        assertThatThrownBy(() -> arm(boardFile)).isInstanceOf(Refusal.class).hasMessage(namedButUnbound());
        assertThat(home.boards().listening()).isEmpty();
        assertThat(home.eventTypesOf(SCOUT)).doesNotContain("BoardArmed");
    }

    @Test
    void refusesToPostARoundWhoseBoardNowNamesAnOpenDecisionItDoesNotBind() throws IOException {
        Board armed = armQuietly(boardFile);
        Files.writeString(boardFile, "<!doctype html>\n<form data-lavish-question=\"close\"><p>Close " + decision + " as overtaken?</p></form>\n");

        assertThatThrownBy(() -> home.postBoardRound().post(boardFile, BoardRounds.LINK, 1, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessage(namedButUnbound());
        assertThat(home.boards().get(armed.id())).contains(armed);
        assertThat(home.eventTypesOf(SCOUT)).doesNotContain("BoardRoundPosted");
    }

    @Test
    void armsABoardThatBindsEveryOpenDecisionItNamesWhateverElseItNumbers() throws IOException {
        Files.writeString(boardFile, "<!doctype html>\n<p>Close " + decision + " as overtaken? D99 and SD1 are not decisions.</p>\n");

        Board armed = armQuietly(boardFile, decision);

        assertThat(armed.bound()).containsExactly(decision);
    }

    @Test
    void armsABoardWhoseMarkupAloneCarriesAnOpenDecisionsNumber() throws IOException {
        DecisionNumber twelfth = openDecisionNumbered(12);
        Files.writeString(boardFile, "<!doctype html>\n<style>h1 { color: #" + twelfth + "; }</style>\n<h1 style=\"border-color:#" + twelfth
                + "\">Lanterns</h1>\n<p>Which lantern?</p>\n");

        Board armed = armQuietly(boardFile);

        assertThat(armed.bound()).isEmpty();
    }

    @Test
    void takesTheBoardOutOfTheDecisionZoneOnceItsOnlyDecisionIsClosedAsOvertaken() {
        armQuietly(boardFile, decision);
        DecisionNumber overtaker = answeredOvertaker();
        int boardsWaitingBefore = home.fleetSnapshot().snapshot().waiting().boards().size();

        home.answerDecision().answer(new TaskReference.ByDecision(decision),
                new GivenAnswer("the lantern answer settles it", null, "", AnswerChannel.CHAT, overtaker), Actor.PRIMARY);

        assertThat(boardsWaitingBefore).isEqualTo(1);
        assertThat(home.fleetSnapshot().snapshot().waiting().isEmpty()).isTrue();
    }

    @Test
    void passesARoundToTheWorkersInboxAndRecordsTheBoundAnswerAsTheCaptainsWord() {
        Board board = armQuietly(boardFile, decision);
        BoardPrompt choice = new BoardPrompt("3", "choice", decision + ": option=B", decision + ": option=B", "section#s2 > form",
                contextOf("decision", decision.toString(), "option", "B"), List.of());
        BoardPrompt annotation = new BoardPrompt("1", "img", "Deck lighting at night", "Too faint in the corner", "section#s1 > img", Map.of(),
                List.of(new BoardAttachment("/tmp/capture.png", "image/png", "capture.png")));

        boolean pollAgain = home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(annotation, choice), false));

        assertThat(pollAgain).isTrue();
        assertThat(message(1).body()).isEqualTo("""
                The captain answered on your research board %s, round 1.
                Prompt 1 (img, at section#s1 > img): Too faint in the corner
                  on: Deck lighting at night
                  attachment: /tmp/capture.png (image/png)
                Prompt 3 (choice, at section#s2 > form): %s: option=B
                  context: decision=%s, option=B
                These go to their decisions as the captain's answers: %s option B.""".formatted(boardFile, decision, decision, decision));
        CaptainAnswer recorded = home.decisions().get(decision).answer();
        assertThat(recorded.verbatim()).isEqualTo(decision + ": option=B");
        assertThat(recorded.option()).isEqualTo(new OptionKey('B'));
        assertThat(recorded.channel()).isEqualTo(AnswerChannel.BOARD);
        assertThat(home.boards().unsettledAnswers()).isEmpty();
        assertThat(home.eventTypesOf(SCOUT)).endsWith("SteerSent", "BoardAnswered");
        assertThat(home.wakes().unacknowledged()).extracting(wake -> wake.wake().kind())
                .contains(WakeKind.BOARD_ANSWERED, WakeKind.DECISION_ANSWERED).doesNotContain(WakeKind.BOARD_ANSWERED_WORKER_GONE);
    }

    @Test
    void wakesThePrimaryWhenARoundArrivesForAScoutWhoseWorkerIsGone() {
        Board board = armQuietly(boardFile, decision);
        home.runtime().closeEveryWindow();

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed("The board's buttons do nothing.")), true));

        assertThat(home.wakes().unacknowledged()).extracting(wake -> wake.wake().kind())
                .contains(WakeKind.BOARD_ANSWERED_WORKER_GONE).doesNotContain(WakeKind.BOARD_ANSWERED);
        assertThat(home.jdbc().sql("select payload from event where type = 'BoardAnswered'").query(String.class).single()).contains("\"workerGone\":true");
    }

    @Test
    void sendsTheBoardAReceiptNamingTheAnswersAndTheirDecisionsWhetherOrNotItsScoutIsStillThere() {
        Board board = armQuietly(boardFile, decision);
        home.workers().update(home.workers().get(scout.id()).orElseThrow().retired(TestHome.START));
        BoardPrompt choice = new BoardPrompt("3", "choice", decision + ": option=B", decision + ": option=B", "section#s2 > form",
                contextOf("decision", decision.toString(), "option", "B"), List.of());

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed("Brighter, please."), choice), false));
        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed("Thank you.")), false));
        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed("Warmer light."), typed("Fewer lamps.")), false));

        assertThat(home.boardHost().replies()).containsExactly(
                "Received 2 answers in round 1. 1 of them names " + decision + ". If I cannot record one of them, I tell you in the session.",
                "Received 1 answer in round 2. It names no decision. If I cannot record it, I tell you in the session.",
                "Received 2 answers in round 3. None of them names a decision. If I cannot record one of them, I tell you in the session.");
        assertThat(home.wakes().unacknowledged()).extracting(wake -> wake.wake().kind()).doesNotContain(WakeKind.BOARD_RECEIPT_NOT_SENT);
    }

    @Test
    void namesTheDecisionInTheReceiptOfARoundWhoseOnlyAnswerAnswersIt() {
        Board board = armQuietly(boardFile, decision);
        BoardPrompt choice = new BoardPrompt("3", "choice", decision + ": option=B", decision + ": option=B", "section#s2 > form",
                contextOf("decision", decision.toString(), "option", "B"), List.of());

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(choice), false));

        assertThat(home.boardHost().replies()).containsExactly("Received 1 answer in round 1. It names " + decision + ". If I cannot record it, I tell you in the session.");
    }

    @Test
    void countsEachAnswerToADecisionInTheReceiptAndSaysTheLastOneCountsWhenTheCaptainAnsweredItTwice() {
        Board board = armQuietly(boardFile, decision);
        BoardPrompt choice = new BoardPrompt("3", "choice", decision + ": option=A", decision + ": option=A", "section#s2 > form",
                contextOf("decision", decision.toString(), "option", "A"), List.of());

        home.receiveBoardFeedback().receive(board.id(),
                new BoardFeedback.Answered(List.of(choice, typed("Brighter, please."), typed(decision + " B, simpler")), false));

        assertThat(home.boardHost().replies()).containsExactly(
                "Received 3 answers in round 1. 2 of them name " + decision + ". The last one counts for " + decision + "."
                        + " If I cannot record one of them, I tell you in the session.");
        assertThat(home.decisions().get(decision).answer().option()).isEqualTo(new OptionKey('B'));
    }

    @Test
    void sendsNoReceiptToABoardWhoseSessionTheCaptainEnded() {
        Board board = armQuietly(boardFile);

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(farewell()), true));

        assertThat(home.boardHost().replies()).isEmpty();
    }

    @Test
    void tellsThePrimaryWhichBoardGotNoReceiptWhenTheReplyFailsAndStillDeliversTheRound() {
        Board board = armQuietly(boardFile, decision);
        home.boardHost().failsToReply("lavish-axi reply exited with 1: the session is not open");

        boolean pollAgain = home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed("Brighter, please.")), false));

        assertThat(pollAgain).isTrue();
        assertThat(message(1).body()).contains("Brighter, please.");
        assertThat(home.wakes().unacknowledged()).filteredOn(wake -> wake.wake().kind() == WakeKind.BOARD_RECEIPT_NOT_SENT).singleElement()
                .satisfies(wake -> assertThat(wake.wake().detail()).isEqualTo("board " + board.id() + " at " + boardFile + " round 1: "
                        + "lavish-axi reply exited with 1: the session is not open"));
        assertThat(home.eventTypesOf(SCOUT)).endsWith("BoardAnswered", "BoardReceiptNotSent");
    }

    @Test
    void tellsThePrimaryWhichBoardGotNoReceiptWhenTheBoardHostBreaksDownWhileReplying() {
        Board board = armQuietly(boardFile, decision);
        home.boardHost().breaksDownWhileReplying("the board host broke down");

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed("Brighter, please.")), false));

        assertThat(home.wakes().unacknowledged()).filteredOn(wake -> wake.wake().kind() == WakeKind.BOARD_RECEIPT_NOT_SENT).singleElement()
                .satisfies(wake -> assertThat(wake.wake().detail()).isEqualTo("board " + board.id() + " at " + boardFile + " round 1: "
                        + "the board host broke down"));
        assertThat(home.eventTypesOf(SCOUT)).endsWith("BoardAnswered", "BoardReceiptNotSent");
    }

    @Test
    void showsEachAnsweredRoundToThePrimaryWithoutDeliveringItToTheScout() {
        Board board = armQuietly(boardFile, decision);
        BoardPrompt choice = new BoardPrompt("3", "choice", decision + ": option=B", decision + ": option=B", "section#s2 > form",
                contextOf("decision", decision.toString(), "option", "B"), List.of());
        BoardPrompt note = new BoardPrompt("1", "message", "Brighter, please.", "Brighter, please.", "", Map.of(), List.of());
        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(note), false));
        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(choice), false));

        AnsweredRounds shown = home.boardRounds().roundsOf(new TaskReference.ById(SCOUT), null);
        AnsweredRounds second = home.boardRounds().roundsOf(new TaskReference.ById(SCOUT), 2);
        boolean unreceived = message(1).receivedAt() == null && message(2).receivedAt() == null;
        List<String> eventsBeforeTheInbox = home.eventTypesOf(SCOUT);
        List<InboxMessage> delivered = home.workerInbox().read(scout.id());

        assertThat(shown.rounds()).extracting(AnsweredRounds.Round::number).containsExactly(1, 2);
        assertThat(shown.rounds().getFirst().prompts()).contains("Prompt 1 (message): Brighter, please.");
        assertThat(second.rounds()).singleElement().satisfies(round -> {
            assertThat(round.file()).isEqualTo(boardFile.toString());
            assertThat(round.prompts()).isEqualTo(message(2).body());
            assertThat(round.answers()).singleElement().satisfies(answer -> {
                assertThat(answer.decision()).isEqualTo(decision);
                assertThat(answer.settledAt()).isNotNull();
            });
        });
        assertThat(unreceived).isTrue();
        assertThat(eventsBeforeTheInbox).doesNotContain("SteerReceived");
        assertThat(delivered).extracting(InboxMessage::number).containsExactly(1, 2);
        assertThatThrownBy(() -> home.boardRounds().roundsOf(new TaskReference.ById(SCOUT), 3)).isInstanceOf(Refusal.class)
                .hasMessage("lantern-research has no board round 3; edi board show lantern-research lists its rounds.");
    }

    @Test
    void raisesTheCardARoundCarriesOnItsOwnTaskAndBindsItUnderTheQuestionThatAnswersIt() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);

        DecisionNumber raised = home.decisions().ofTask(SCOUT).orElseThrow().number();
        assertThat(armed.bindings()).containsExactly(new BoardBinding(raised, CLOSE_OUT));
        assertThat(home.boards().get(armed.id())).contains(armed);
        assertThat(home.decisions().get(raised).card()).isEqualTo(CLOSE_OUT_CARD.card());
        assertThat(home.decisions().get(raised).isOpen()).isTrue();
        assertThat(home.eventTypesOf(SCOUT)).endsWith("DecisionRaised", "BoardArmed");
        assertThat(home.jdbc().sql("select actor from event where type = 'DecisionRaised' and task_id = :task").param("task", SCOUT.value())
                .query(String.class).single()).isEqualTo("worker:" + scout.id());
    }

    @Test
    void answersTheRaisedCardWithTheBoardsWordsWhenTheCaptainChoosesOnTheBoard() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);

        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));

        CaptainAnswer recorded = home.decisions().ofTask(SCOUT).orElseThrow().answer();
        assertThat(recorded.verbatim()).isEqualTo("Close-out decision: option A");
        assertThat(recorded.option()).isEqualTo(new OptionKey('A'));
        assertThat(recorded.channel()).isEqualTo(AnswerChannel.BOARD);
        assertThat(home.boards().answersOf(armed.id())).singleElement().satisfies(answer -> assertThat(answer.refusedBecause()).isNull());
    }

    @Test
    void leavesTheRoundTheOnlyMessageForAScoutThatWaitsOnNoQuestionWhenTheCaptainAnswersItsCardOnTheBoard() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);

        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));

        assertThat(home.inbox().allOf(SCOUT)).singleElement()
                .satisfies(round -> assertThat(round.body()).startsWith("The captain answered on your research board " + boardFile + ", round 1."));
    }

    @Test
    void refusesToRaiseTheCardAgainOnceTheCaptainAnsweredIt() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);
        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));
        DecisionNumber answered = armed.bound().getFirst();

        assertThatThrownBy(() -> armQuietlyCarrying(CLOSE_OUT_CARD)).isInstanceOf(Refusal.class)
                .hasMessage(answered + " on lantern-research already holds the captain's answer to \"Close the lantern work out?\" (\"Close-out "
                        + "decision: option A\"), so a board round raises it no more; arm the round without --card, or give a new question its own title.");
        assertThat(home.decisions().get(answered).answer().option()).isEqualTo(new OptionKey('A'));
    }

    @Test
    void raisesNothingWhenARoundCarriesTheAnsweredCardWithNewContextAndTellsTheScout() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);
        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));
        DecisionNumber answered = armed.bound().getFirst();
        DecisionCard original = CLOSE_OUT_CARD.card();
        BoardCard withNewEvidence = new BoardCard(CLOSE_OUT, new DecisionCard(original.title(), original.context() + " The 2026 data agrees.",
                original.options(), original.recommendation()));
        int raisedBefore = home.decisions().lastNumberIssued();

        assertThatThrownBy(() -> armQuietlyCarrying(withNewEvidence)).isInstanceOf(Refusal.class)
                .hasMessageStartingWith(answered + " on lantern-research already holds the captain's answer to \"Close the lantern work out?\"");
        assertThat(home.decisions().lastNumberIssued()).isEqualTo(raisedBefore);
        assertThat(home.decisions().ofTask(SCOUT).orElseThrow().number()).isEqualTo(answered);
    }

    @Test
    void raisesNothingForAnAnsweredCardEvenAfterALaterQuestionOnItsTaskWasAnswered() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);
        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));
        DecisionNumber answered = armed.bound().getFirst();
        DecisionNumber later = armQuietlyCarrying(new BoardCard("spare-bulbs", Cards.card("Order spare bulbs?"))).bound().getLast();
        home.answerDecision().answer(new TaskReference.ByDecision(later), new GivenAnswer(later + " A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);

        assertThatThrownBy(() -> armQuietlyCarrying(CLOSE_OUT_CARD)).isInstanceOf(Refusal.class)
                .hasMessageStartingWith(answered + " on lantern-research already holds the captain's answer");
        assertThat(home.decisions().ofTask(SCOUT).orElseThrow().number()).isEqualTo(later);
    }

    @Test
    void raisesANewCardAfterTheCaptainAnsweredTheLastAsANewDecision() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);
        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));
        DecisionNumber answered = armed.bound().getFirst();
        BoardCard nextQuestion = new BoardCard("spare-bulbs", Cards.card("Order spare bulbs?"));

        Board again = armQuietlyCarrying(nextQuestion);

        DecisionNumber raised = home.decisions().ofTask(SCOUT).orElseThrow().number();
        assertThat(raised).isNotEqualTo(answered);
        assertThat(again.bindings()).contains(new BoardBinding(raised, "spare-bulbs"));
        assertThat(home.decisions().get(answered).answer().verbatim()).isEqualTo("Close-out decision: option A");
    }

    @Test
    void raisesTheRevisedCardOfItsOwnBoardAgainUnderTheSameNumberWhileItIsOpen() {
        DecisionNumber first = armQuietlyCarrying(CLOSE_OUT_CARD).bound().getFirst();
        BoardCard revised = new BoardCard(CLOSE_OUT, Cards.authorising("Close the lantern work out now?", CaptainWordAct.PROMOTE));

        Board again = armQuietlyCarrying(revised);

        assertThat(again.bindings()).containsExactly(new BoardBinding(first, CLOSE_OUT));
        assertThat(home.decisions().get(first).card()).isEqualTo(revised.card());
    }

    @Test
    void refusesACardThatWouldReplaceADecisionTheTaskAlreadyHolds() {
        DecisionNumber held = home.raiseDecision().raise(new TaskReference.ById(SCOUT), Cards.card("Drop the lantern work?"), Actor.PRIMARY);

        assertThatThrownBy(() -> armQuietlyCarrying(CLOSE_OUT_CARD)).isInstanceOf(Refusal.class)
                .hasMessage(held + " already waits on the captain on lantern-research (\"Drop the lantern work?\"); if the board answers it, arm the "
                        + "round with that very card under --card, or report the new question to EDI with edi status needs-decision --key <question>.");
        assertThat(home.decisions().get(held).card().title()).isEqualTo("Drop the lantern work?");
        assertThat(home.boards().listening()).isEmpty();
    }

    @Test
    void keepsTheCardBoundUnderItsQuestionWhenTheBoardIsArmedAgainWithoutItOrByItsNumber() {
        DecisionNumber raised = armQuietlyCarrying(CLOSE_OUT_CARD).bound().getFirst();
        armQuietly(boardFile, raised);

        Board again = home.armBoard().arm(scout.id(), new TaskReference.ById(SCOUT), boardFile, BoardRounds.asking(2));
        home.receiveBoardFeedback().receive(again.id(), new BoardFeedback.Answered(List.of(closeOutChosen("B")), false));

        assertThat(again.bindings()).containsExactly(new BoardBinding(raised, CLOSE_OUT));
        assertThat(home.decisions().get(raised).answer().option()).isEqualTo(new OptionKey('B'));
        assertThat(home.decisions().get(raised).answer().channel()).isEqualTo(AnswerChannel.BOARD);
    }

    @Test
    void keepsTheCardAnsweredOnATickedBoardOffTheCaptainsListOnceTheBoardIsArmedAgain() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);
        DecisionNumber raised = armed.bound().getFirst();
        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));
        home.tickACall().tick(new CallKey.OfABoard(armed.id()), Actor.CAPTAIN, "");

        Board again = home.armBoard().arm(scout.id(), new TaskReference.ById(SCOUT), boardFile, BoardRounds.asking(2));

        assertThat(again.bound()).doesNotContain(raised);
        assertThat(home.fleetSnapshot().snapshot().dealtWith().decisions()).extracting(answered -> answered.decision().number()).doesNotContain(raised);
    }

    @Test
    void raisesItsOwnOpenCardAgainOnABoardArmedAfreshOnceTheSessionEnded() {
        Board first = armQuietlyCarrying(CLOSE_OUT_CARD);
        DecisionNumber raised = first.bound().getFirst();
        home.receiveBoardFeedback().receive(first.id(), new BoardFeedback.ClosedEmpty());

        Board fresh = armQuietlyCarrying(CLOSE_OUT_CARD);
        home.receiveBoardFeedback().receive(fresh.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));

        assertThat(fresh.id()).isNotEqualTo(first.id());
        assertThat(fresh.bindings()).containsExactly(new BoardBinding(raised, CLOSE_OUT));
        assertThat(home.decisions().get(raised).answer().option()).isEqualTo(new OptionKey('A'));
    }

    @Test
    void keepsTheOpenDecisionsOfABoardWhoseSessionTheCaptainEndedBoundUnderTheirQuestionWhenItsScoutArmsItAgain() {
        DecisionNumber raised = armQuietlyCarrying(CLOSE_OUT_CARD).bound().getFirst();
        Board ended = armQuietly(boardFile, raised, decision);
        answerInChat();
        home.receiveBoardFeedback().receive(ended.id(), new BoardFeedback.ClosedEmpty());

        Board again = home.armBoard().arm(scout.id(), new TaskReference.ById(SCOUT), boardFile, BoardRounds.asking(1));
        home.receiveBoardFeedback().receive(again.id(), new BoardFeedback.Answered(List.of(closeOutChosen("B")), false));

        assertThat(again.id()).isNotEqualTo(ended.id());
        assertThat(again.bindings()).containsExactly(new BoardBinding(raised, CLOSE_OUT));
        assertThat(home.decisions().get(raised).answer().option()).isEqualTo(new OptionKey('B'));
        assertThat(home.decisions().get(raised).answer().channel()).isEqualTo(AnswerChannel.BOARD);
    }

    @Test
    void raisesTheRevisedCardOfABoardWhoseSessionTheCaptainEndedAgainUnderTheSameNumber() {
        Board first = armQuietlyCarrying(CLOSE_OUT_CARD);
        DecisionNumber raised = first.bound().getFirst();
        home.receiveBoardFeedback().receive(first.id(), new BoardFeedback.ClosedEmpty());
        BoardCard revised = new BoardCard(CLOSE_OUT, Cards.authorising("Close the lantern work out now?", CaptainWordAct.PROMOTE));

        Board fresh = armQuietlyCarrying(revised);

        assertThat(fresh.bindings()).containsExactly(new BoardBinding(raised, CLOSE_OUT));
        assertThat(home.decisions().get(raised).card()).isEqualTo(revised.card());
    }

    @Test
    void refusesABoardAnswerToAnOlderAnsweredCardInsteadOfAnsweringTheNewerOneOnItsTask() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);
        DecisionNumber older = armed.bound().getFirst();
        home.boards().save(armed.answeredOnceMore().answersIn(new BoardFeedback.Answered(List.of(closeOutChosen("B")), false),
                number -> home.decisions().get(number).card(), TestHome.START).getFirst());
        home.answerDecision().answer(new TaskReference.ByDecision(older), new GivenAnswer("A: close now", new OptionKey('A'), "", AnswerChannel.CONSOLE),
                Actor.CAPTAIN);
        DecisionNumber newer = armQuietlyCarrying(new BoardCard("spare-bulbs", Cards.card("Order spare bulbs?"))).bound().getLast();

        home.settleBoardAnswers().settleEveryUnsettled();

        assertThat(home.decisions().get(newer).isOpen()).isTrue();
        assertThat(home.decisions().get(older).answer().option()).isEqualTo(new OptionKey('A'));
        assertThat(home.boards().answersOf(armed.id())).singleElement()
                .satisfies(answer -> assertThat(answer.refusedBecause()).isEqualTo(older + " is already answered: \"A: close now\""));
    }

    @Test
    void refusesABoardAnswerToARaisedCardTheCaptainAnsweredInTheConsoleMeanwhile() {
        Board armed = armQuietlyCarrying(CLOSE_OUT_CARD);
        DecisionNumber raised = armed.bound().getFirst();
        home.answerDecision().answer(new TaskReference.ByDecision(raised), new GivenAnswer("B: keep it", new OptionKey('B'), "", AnswerChannel.CONSOLE),
                Actor.CAPTAIN);

        home.receiveBoardFeedback().receive(armed.id(), new BoardFeedback.Answered(List.of(closeOutChosen("A")), false));

        assertThat(home.decisions().get(raised).answer().channel()).isEqualTo(AnswerChannel.CONSOLE);
        assertThat(home.boards().answersOf(armed.id())).singleElement()
                .satisfies(answer -> assertThat(answer.refusedBecause()).isEqualTo(raised + " is already answered: \"B: keep it\""));
        assertThat(home.wakes().unacknowledged()).extracting(wake -> wake.wake().kind()).contains(WakeKind.BOARD_ANSWER_REFUSED);
        assertThat(home.jdbc().sql("select reason from rule_fired where rule = 'board.answer'").query(String.class).list())
                .containsExactly(raised + " is already answered: \"(quoted)\"");
    }

    @Test
    void stopsListeningOnceTheCaptainEndsTheSessionAndTakesAnEmptyCloseAsNoNews() throws IOException {
        Board answered = armQuietly(boardFile);
        Path second = Files.writeString(boardFile.resolveSibling("round-two.html"), "<!doctype html>\n");
        Board closedEmpty = armQuietly(second);

        boolean afterLastWords = home.receiveBoardFeedback().receive(answered.id(), new BoardFeedback.Answered(List.of(farewell()), true));
        boolean afterEmptyClose = home.receiveBoardFeedback().receive(closedEmpty.id(), new BoardFeedback.ClosedEmpty());

        assertThat(afterLastWords).isFalse();
        assertThat(afterEmptyClose).isFalse();
        assertThat(home.boards().listening()).isEmpty();
        assertThat(message(1).body()).endsWith("The captain ended the board session, so its answers no longer reach you.");
        assertThat(home.inbox().get(SCOUT, 2)).isEmpty();
        assertThat(home.eventTypesOf(SCOUT)).endsWith("BoardAnswered", "BoardClosed");
    }

    @Test
    void recordsNothingForADisconnectAFailureOrARoundThatArrivesAfterTheBoardStopped() {
        Board board = armQuietly(boardFile);
        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.ClosedEmpty());

        assertThat(home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Disconnected())).isFalse();
        assertThat(home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Failed("the server restarted"))).isFalse();
        assertThat(home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(farewell()), false))).isFalse();
        assertThat(home.inbox().unacknowledgedOf(SCOUT)).isEmpty();
    }

    @Test
    void refusesABoardAnswerToADecisionAnsweredMeanwhileAndTellsThePrimary() {
        Board board = armQuietly(boardFile, decision);
        answerInChat();

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed(decision + " B")), false));

        assertThat(home.decisions().get(decision).answer().channel()).isEqualTo(AnswerChannel.CHAT);
        assertThat(home.boards().answersOf(board.id())).singleElement()
                .satisfies(answer -> assertThat(answer.refusedBecause()).startsWith(decision + " is already answered"));
        assertThat(home.wakes().unacknowledged()).filteredOn(wake -> wake.wake().kind() == WakeKind.BOARD_ANSWER_REFUSED).singleElement()
                .satisfies(wake -> assertThat(wake.wake().detail()).isEqualTo("board %s round 1: %s (\"%s B\"): %s is already answered: \"%s A\""
                        .formatted(board.id(), decision, decision, decision, decision)));
    }

    @Test
    void tellsTheScoutThatABoardAnswerToAnAlreadyAnsweredDecisionWasRefusedNotRecorded() {
        Board board = armQuietly(boardFile, decision);
        answerInChat();

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed(decision + " B")), false));

        assertThat(message(1).body()).doesNotContain("records").endsWith("These go to their decisions as the captain's answers: %s option B."
                .formatted(decision));
        assertThat(message(2).body()).isEqualTo("The captain's board answer to %s (\"%s B\") was refused: %s is already answered: \"%s A\""
                .formatted(decision, decision, decision, decision));
        assertThat(home.decisions().get(decision).answer().option()).isEqualTo(new OptionKey('A'));
    }

    @Test
    void tellsTheScoutThatABoardAnswerWithAnOptionTheCardDoesNotOfferWasRefused() {
        Board board = armQuietly(boardFile, decision);
        BoardPrompt choice = new BoardPrompt("4", "choice", decision + ": option=Z", decision + ": option=Z", "section#s2 > form",
                contextOf("decision", decision.toString(), "option", "Z"), List.of());

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(choice), false));

        assertThat(home.decisions().get(decision).isOpen()).isTrue();
        assertThat(message(2).body()).isEqualTo("The captain's board answer to %s (\"%s: option=Z\") was refused: %s offers no option Z."
                .formatted(decision, decision, decision));
        assertThat(home.boards().answersOf(board.id())).singleElement()
                .satisfies(answer -> assertThat(answer.refusedBecause()).isEqualTo(decision + " offers no option Z."));
        assertThat(home.wakes().unacknowledged()).extracting(wake -> wake.wake().kind()).contains(WakeKind.BOARD_ANSWER_REFUSED);
    }

    @Test
    void closesTheBoundDecisionAsOvertakenByTheDecisionTheCaptainsClosingChoiceNames() {
        Board board = armQuietly(boardFile, decision);
        DecisionNumber overtaker = answeredOvertaker();

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(closeAsOvertakenBy(overtaker.toString())), false));

        CaptainAnswer recorded = home.decisions().get(decision).answer();
        assertThat(recorded.overtakenBy()).isEqualTo(overtaker);
        assertThat(recorded.option()).isNull();
        assertThat(recorded.verbatim()).isEqualTo(CLOSE_AS_OVERTAKEN);
        assertThat(recorded.channel()).isEqualTo(AnswerChannel.BOARD);
        assertThat(home.decisions().get(decision).answerForItsWorker()).contains("Closed as overtaken by " + overtaker);
        assertThat(home.boards().answersOf(board.id())).singleElement()
                .satisfies(answer -> assertThat(answer.isSettled()).isTrue())
                .satisfies(answer -> assertThat(answer.refusedBecause()).isNull());
    }

    @Test
    void leavesTheBoundDecisionOpenAndTellsThePrimaryWhenTheBoardsAnswerChoosesNoOptionAndNamesNoOvertaker() {
        Board board = armQuietly(boardFile, decision);

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed(decision + " No, keep it open")), false));

        String because = decision + " was not closed: the board's answer chose none of its options and named no decision that overtook it; the "
                + "primary reads the captain's words and answers " + decision + ", closes it as overtaken or keeps it in the chat.";
        assertThat(home.decisions().get(decision).isOpen()).isTrue();
        assertThat(home.boards().answersOf(board.id())).singleElement().satisfies(answer -> assertThat(answer.refusedBecause()).isEqualTo(because));
        assertThat(home.eventTypesOf(SCOUT)).contains("BoardAnswerRefused");
        assertThat(home.wakes().unacknowledged()).extracting(wake -> wake.wake().kind()).contains(WakeKind.BOARD_ANSWER_REFUSED);
        assertThat(message(2).body()).isEqualTo("The captain's board answer to %s (\"%s No, keep it open\") was refused: %s"
                .formatted(decision, decision, because));
    }

    @Test
    void refusesAReplyChoosingNoOptionToADecisionAnsweredMeanwhileAsAlreadyAnswered() {
        Board board = armQuietly(boardFile, decision);
        answerInChat();

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(typed(decision + " No, keep it open")), false));

        assertThat(home.boards().answersOf(board.id())).singleElement()
                .satisfies(answer -> assertThat(answer.refusedBecause()).isEqualTo(decision + " is already answered: \"" + decision + " A\""));
    }

    @Test
    void refusesAClosingChoiceThatNamesTheBoundDecisionItselfOrNoKnownDecisionAsItsOvertaker() {
        Board board = armQuietly(boardFile, decision);

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(closeAsOvertakenBy(decision.toString())), false));
        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(closeAsOvertakenBy("D99")), false));

        assertThat(home.decisions().get(decision).isOpen()).isTrue();
        assertThat(home.boards().answersOf(board.id())).extracting(BoardAnswer::refusedBecause).containsExactly(
                decision + " cannot be overtaken by itself; name the decision whose answer settled it.",
                "No decision is numbered D99.");
    }

    @Test
    void refusesAClosingChoiceThatClosesABoundTicketDecisionAsOvertaken() {
        DecisionNumber ticketDecision = home.ticketProposals().propose(new TicketProposal(LAMP_CHOICE,
                new TicketDraft(new ProjectKey("HRN"), "Story", "Choose the lamp", "Brass.", null, List.of(), ""), List.of()), Actor.CORE);
        Board board = armQuietly(boardFile, ticketDecision);
        DecisionNumber overtaker = answeredOvertaker();

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(new BoardPrompt("5", "choice", CLOSE_AS_OVERTAKEN,
                CLOSE_AS_OVERTAKEN, "section#close > form", contextOf("decision", ticketDecision.toString(), "overtakenBy", overtaker.toString()),
                List.of())), false));

        assertThat(home.decisions().get(ticketDecision).isOpen()).isTrue();
        assertThat(home.boards().answersOf(board.id())).singleElement().extracting(BoardAnswer::refusedBecause).isEqualTo(ticketDecision
                + " chooses the ticket of choose-lamp, so it is never closed as overtaken: it closes only by one of its options, by edi task key choose-lamp "
                + "<KEY> or by edi task drop choose-lamp on the captain's drop word; otherwise edi decision keep " + ticketDecision + " --despite "
                + overtaker + " keeps it open.");
    }

    @Test
    void settlesABoardAnswerAfterACrashWithoutAnsweringTwice() {
        Board board = armQuietly(boardFile, decision);
        home.boards().save(board.answeredOnceMore().answersIn(new BoardFeedback.Answered(List.of(typed(decision + " B")), false),
                number -> home.decisions().get(number).card(), TestHome.START).getFirst());
        home.answerDecision().answer(new TaskReference.ByDecision(decision), new GivenAnswer(decision + " B", new OptionKey('B'), "", AnswerChannel.BOARD),
                Actor.CAPTAIN);

        home.settleBoardAnswers().settleEveryUnsettled();

        assertThat(home.boards().unsettledAnswers()).isEmpty();
        assertThat(home.boards().answersOf(board.id())).singleElement().satisfies(answer -> assertThat(answer.refusedBecause()).isNull());
    }

    @Test
    void keepsARoundUnreadInTheInboxOfAWorkerWhoseWindowIsGone() {
        Board board = armQuietly(boardFile);
        home.runtime().closeEveryWindow();

        home.receiveBoardFeedback().receive(board.id(), new BoardFeedback.Answered(List.of(farewell()), false));

        assertThat(message(1).isReceived()).isFalse();
        assertThat(home.runtime().typedLines()).isEmpty();
    }

    @Test
    void restartsAListenerThatStoppedInTheNextRound() throws InterruptedException {
        var firstPoll = home.boardHost().expectPolls(1);
        Board board = arm(boardFile);
        FakeBoardHost.await(firstPoll);

        var secondPoll = home.boardHost().expectPolls(1);
        for (int round = 0; round < ROUNDS_UNTIL_THE_LISTENER_RESTARTS && secondPoll.getCount() > 0; round++) {
            home.boardListeners().keepListening();
            secondPoll.await(ROUND_PATIENCE.toMillis(), TimeUnit.MILLISECONDS);
        }

        FakeBoardHost.await(secondPoll);
        assertThat(home.boardHost().listeners()).hasSizeGreaterThanOrEqualTo(2).allMatch(board.listener()::equals);
    }

    @Test
    void stopsTheListenerOfABoardWhoseTaskIsForgotten() throws InterruptedException {
        home.boardHost().holdsTheNextPollOpen();
        var polled = home.boardHost().expectPolls(1);
        arm(boardFile);
        FakeBoardHost.await(polled);

        home.boardListeners().forget(SCOUT);

        home.boardHost().awaitStopOfTheHeldPoll();
    }

    private Board arm(Path file, DecisionNumber... bound) {
        return home.armBoard().arm(scout.id(), new TaskReference.ById(SCOUT), file, BoardRounds.binding(bound));
    }

    private Board armQuietly(Path file, DecisionNumber... bound) {
        home.boardHost().holdsTheNextPollOpen();
        return arm(file, bound);
    }

    private void answerInChat() {
        home.answerDecision().answer(new TaskReference.ByDecision(decision), new GivenAnswer(decision + " A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
    }

    private String namedButUnbound() {
        return "The board names open decisions this round does not bind: " + decision + "; only its scout's edi board arm --bind " + decision
                + " binds them, with them left out of --questions, so the captain's answer on this board reaches them; otherwise take their numbers off "
                + "the board and report the proposal to EDI with edi status needs-decision --key <question>.";
    }

    private InboxMessage message(int number) {
        return home.inbox().get(SCOUT, number).orElseThrow();
    }

    private static Map<String, String> contextOf(String firstField, String firstValue, String secondField, String secondValue) {
        Map<String, String> context = new LinkedHashMap<>();
        context.put(firstField, firstValue);
        context.put(secondField, secondValue);
        return context;
    }

    private Board armQuietlyCarrying(BoardCard card) {
        home.boardHost().holdsTheNextPollOpen();
        return home.armBoard().arm(scout.id(), new TaskReference.ById(SCOUT), boardFile, new BoardRound(BoardRounds.LINK, 0, List.of(), card));
    }

    private static BoardPrompt closeOutChosen(String option) {
        return new BoardPrompt("7", "choice", "Close out: " + option, "Close-out decision: option " + option, "section#decision > form",
                contextOf("question", CLOSE_OUT, "answer", option), List.of());
    }

    private DecisionNumber openDecisionNumbered(int number) {
        DecisionNumber latest = decision;
        while (latest.value() < number) {
            latest = home.raiseDecision().raise(new TaskReference.ById(LAMP_CHOICE), Cards.card("Which lamp, take " + (latest.value() + 1) + "?"),
                    Actor.PRIMARY);
        }
        return latest;
    }

    private DecisionNumber answeredOvertaker() {
        DecisionNumber overtaker = home.raiseDecision().raise(new TaskReference.ById(SCOUT), Cards.card("Which lantern?"), Actor.PRIMARY);
        home.answerDecision().answer(new TaskReference.ByDecision(overtaker), new GivenAnswer(overtaker + " A", new OptionKey('A'), "", AnswerChannel.CHAT),
                Actor.PRIMARY);
        return overtaker;
    }

    private BoardPrompt closeAsOvertakenBy(String overtaker) {
        return new BoardPrompt("5", "choice", CLOSE_AS_OVERTAKEN, CLOSE_AS_OVERTAKEN, "section#close > form",
                contextOf("decision", decision.toString(), "overtakenBy", overtaker), List.of());
    }

    private static BoardPrompt farewell() {
        return typed("All done for now.");
    }

    private static BoardPrompt typed(String words) {
        return new BoardPrompt("", "message", "Freeform message", words, "", Map.of(), List.of());
    }
}
