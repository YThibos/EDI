package io.github.ythibos.edi.application.primary;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.wake.StreamPoll;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.PrimarySession;
import io.github.ythibos.edi.domain.primary.PrimaryWait;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionProcess;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.Standing;
import io.github.ythibos.edi.domain.primary.TurnEnd;
import io.github.ythibos.edi.domain.reply.HeadingFrame;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.worker.LimitStop;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.PromptShapes;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TestProcesses;
import io.github.ythibos.edi.testing.WorkerFixtures;

class PrimaryHooksTest {

    private static final StatusKey LAMP_CHOICE = new StatusKey("lamp-choice");
    private static final String THREE_NUMBERED_ASKS = "1. How is the lamp?\n2. Paint the wall.\n3. Who keeps the bell?";
    private static final Reply UNHEADED = new Reply("The lamp burns, the wall is painted and the keeper has the bell.");
    private static final Reply HEADED = new Reply(HeadingFrame.TOP + "\n║  1. THE LAMP\n" + HeadingFrame.BOTTOM + "\nIt burns.");

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHome() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
    }

    @Test
    void givesANewSessionTheRoleOnlyWhenNoLiveSessionHoldsIt() throws IOException {
        Process running = processes.register(new ProcessBuilder("sleep", "30").start());
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        home.primaryHooks().sessionStarted(first, running.pid(), SessionSource.LAUNCH);
        home.primaryHooks().sessionStarted(second, null, SessionSource.LAUNCH);

        assertThat(home.primarySessions().standingOf(first)).isEqualTo(Standing.PRIMARY);
        assertThat(home.primarySessions().standingOf(second)).isEqualTo(Standing.STANDBY);

        running.destroyForcibly();
        TestProcesses.awaitExit(running.toHandle());
        UUID third = UUID.randomUUID();
        home.primaryHooks().sessionStarted(third, null, SessionSource.LAUNCH);

        assertThat(home.primarySessions().standingOf(third)).isEqualTo(Standing.PRIMARY);
        assertThat(home.primarySessions().standingOf(first)).isEqualTo(Standing.STANDBY);
    }

    @Test
    void keepsTheRoleOfALiveSessionAcrossACoreRestartUntilAnotherProcessReusesItsId() throws IOException {
        Process claude = processes.register(new ProcessBuilder("sleep", "30").start());
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, claude.pid(), SessionSource.LAUNCH);
        TestHome restarted = home.restarted();

        assertThat(restarted.primarySessions().standingOf(primary)).isEqualTo(Standing.PRIMARY);

        recordTheStartOneTickLater(restarted, primary);

        assertThat(restarted.primarySessions().standingOf(primary)).isEqualTo(Standing.UNCLAIMED);
        claude.destroyForcibly();
        assertThat(TestProcesses.awaitExit(claude.toHandle())).isTrue();
    }

    @Test
    void keepsTheRoleWhenTheSameSessionStartsAgainAndFreesItWhenTheSessionEnds() {
        UUID primary = UUID.randomUUID();
        UUID standby = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().sessionStarted(standby, null, SessionSource.LAUNCH);
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);

        assertThat(home.primarySessions().standingOf(primary)).isEqualTo(Standing.PRIMARY);

        home.primaryHooks().sessionEnded(primary, null);

        assertThat(home.primarySessions().standingOf(standby)).isEqualTo(Standing.UNCLAIMED);
    }

    @Test
    void endsATurnWithWorkInFlightOnlyWhileAWakeStreamIsLive() {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "How is the lamp?", null);

        TurnEnd blind = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();
        streamIn(primary, home.processes().ownId(), true);
        TurnEnd streaming = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();

        assertThat(blind).isEqualTo(TurnEnd.STARTS_THE_WAIT);
        assertThat(blind.instruction()).isEqualTo("Work is in flight and no wake stream is live: start edi wait --follow alone with the Monitor tool, then stop.");
        assertThat(streaming).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void holdsTheTurnWhileAnAnsweredDecisionLeavesItsWorkersQuestionUnresolved() {
        Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "How is the lamp?", null);
        streamIn(primary, home.processes().ownId(), true);
        home.recordStatus().report(worker.id(), StatusState.NEEDS_DECISION, LAMP_CHOICE, null, "Brass or oil?");
        recordAnAnswerThatNeverReachedTheWorker(home.raiseDecision().raise(TaskReference.parse("fit-lamp"), Cards.card("Brass or oil?"), Actor.PRIMARY));

        TurnEnd held = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();
        home.steerWorker().steer(TaskReference.parse("fit-lamp"), "Use the oil lamp.", LAMP_CHOICE, Actor.PRIMARY);
        TurnEnd carried = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();

        assertThat(held).isEqualTo(TurnEnd.CARRIES_THE_ANSWERS);
        assertThat(home.undeliveredAnswers().waiting()).isEmpty();
        assertThat(carried).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void doesNotHoldTheTurnForAQuestionAskedAfterTheAnsweredDecisionWasRaised() {
        Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "How is the lamp?", null);
        streamIn(primary, home.processes().ownId(), true);
        home.recordStatus().report(worker.id(), StatusState.NEEDS_DECISION, LAMP_CHOICE, null, "Brass or oil?");
        DecisionNumber raised = home.raiseDecision().raise(TaskReference.parse("fit-lamp"), Cards.card("Brass or oil?"), Actor.PRIMARY);
        home.clock().advance(Duration.ofMinutes(5));
        home.recordStatus().report(worker.id(), StatusState.BLOCKED, new StatusKey("nm-4-review"), null, "The review asks about the wiring.");
        home.clock().advance(Duration.ofMinutes(5));
        recordAnAnswerThatNeverReachedTheWorker(raised);

        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void seesTheWakeStreamLiveUntilItsProcessIsGone() throws IOException {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "How is the lamp?", null);
        PrimaryWait beforeAnyStream = home.primaryWaits().current();
        Process stream = processes.register(new ProcessBuilder("sleep", "30").start());
        streamIn(primary, stream.pid(), true);
        Instant started = home.clock().now();
        home.clock().advance(Duration.ofMinutes(5));

        PrimaryWait following = home.primaryWaits().current();
        stream.destroy();
        TestProcesses.awaitExit(stream.toHandle());
        PrimaryWait afterItDied = home.primaryWaits().current();

        assertThat(beforeAnyStream).isEqualTo(new PrimaryWait(PrimaryWait.Sighting.MISSING, null, 1));
        assertThat(following).isEqualTo(new PrimaryWait(PrimaryWait.Sighting.FOLLOWING, started, 1));
        assertThat(afterItDied).isEqualTo(new PrimaryWait(PrimaryWait.Sighting.MISSING, null, 1));
        assertThat(afterItDied.needsAWait()).isTrue();
        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.STARTS_THE_WAIT);
    }

    @Test
    void tellsAWaitForOneWakeFromTheWakeStream() {
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "How is the lamp?", null);
        streamIn(primary, home.processes().ownId(), false);

        assertThat(home.primaryWaits().current().sighting()).isEqualTo(PrimaryWait.Sighting.WAITING_ONCE);
        assertThat(home.primaryWaits().current().needsAWait()).isFalse();
    }

    @Test
    void neverHoldsAStandbySessionsStopOrBlocksOneTurnMoreThanThreeTimes() {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        UUID primary = UUID.randomUUID();
        UUID standby = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().sessionStarted(standby, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(standby, null, PromptId.UNNAMED, "<task-notification>done</task-notification>", null);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "How is the lamp?", null);

        assertThat(home.primaryHooks().stopping(standby, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
        for (int block = 0; block < 3; block++) {
            assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.STARTS_THE_WAIT);
        }
        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void holdsTheFirstStopOfAnIdleSessionOnceForItsMissingWakeStream() {
        UUID primary = primaryPromptedWith("Good morning.");

        TurnEnd held = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();
        TurnEnd again = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();
        home.clock().advance(Duration.ofMinutes(10));
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "And the bell?", null);
        TurnEnd nextTurn = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();

        assertThat(held).isEqualTo(TurnEnd.LISTENS_WHILE_IDLE);
        assertThat(held.instruction()).contains("Monitor tool", "edi wait --follow");
        assertThat(List.of(again, nextTurn)).containsOnly(TurnEnd.ENDS);
        assertThat(home.ruleReport().since(TestHome.START).fired()).extracting(fired -> fired.rule()).containsExactly("wake.one-wake-stream");
    }

    @Test
    void letsAnIdleSessionStopWhileItsWakeStreamIsLiveAndHoldsItOnceWhenTheStreamHasEnded() {
        UUID primary = primaryPromptedWith("Good morning.");
        TurnEnd beforeAnyStream = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();
        home.clock().advance(Duration.ofSeconds(5));
        UUID stream = UUID.randomUUID();
        home.waitForWakes().heard(primary, new StreamPoll(stream, home.processes().ownId(), true, List.of(), false));

        TurnEnd listening = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();
        home.waitForWakes().heard(primary, new StreamPoll(stream, home.processes().ownId(), true, List.of(), true));
        home.clock().advance(Duration.ofMinutes(30));
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, PromptShapes.MONITOR_STREAM_ENDED, null);
        TurnEnd afterItEnded = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();
        TurnEnd again = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();

        assertThat(List.of(beforeAnyStream, listening, afterItEnded, again))
                .containsExactly(TurnEnd.LISTENS_WHILE_IDLE, TurnEnd.ENDS, TurnEnd.LISTENS_WHILE_IDLE, TurnEnd.ENDS);
    }

    @Test
    void holdsAnIdleSessionsStopAgainOnceTheSessionEndedAndWasResumed() {
        UUID primary = primaryPromptedWith("Good morning.");
        home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED);
        home.primaryHooks().sessionEnded(primary, null);
        home.primaryHooks().sessionStarted(primary, null, SessionSource.RESTART);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "Where were we?", null);

        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.LISTENS_WHILE_IDLE);
    }

    @Test
    void holdsForTheMissingWakeStreamAfterTheReplyGotItsHeadings() {
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, THREE_NUMBERED_ASKS, null);

        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.LAYS_OUT_THE_REPLY);
        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, HEADED).end()).isEqualTo(TurnEnd.LISTENS_WHILE_IDLE);
        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, HEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void neverHoldsTheStopOfAnIdleStandbySession() {
        primaryPromptedWith("Good morning.");
        UUID standby = UUID.randomUUID();
        home.primaryHooks().sessionStarted(standby, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(standby, null, PromptId.UNNAMED, "<task-notification>done</task-notification>", null);

        assertThat(home.primaryHooks().stopping(standby, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void tellsTheNextSessionThatThePreviousPrimaryStoppedOnItsUsageLimit() throws IOException {
        Instant reset = home.clock().now().plus(Duration.ofHours(2));
        home.runtime().transcriptEndsOn(new LimitStop(home.clock().now(), new UsageLimit("session limit", reset)));
        UUID stopped = UUID.randomUUID();
        home.primaryHooks().sessionStarted(stopped, null, SessionSource.LAUNCH);
        home.primaryHooks().stopFailed(stopped, "/transcripts/stopped.jsonl");
        home.primaryHooks().sessionEnded(stopped, null);

        home.clock().advance(Duration.ofMinutes(1));
        UUID next = UUID.randomUUID();
        home.primaryHooks().sessionStarted(next, null, SessionSource.LAUNCH);
        home.clock().advance(Duration.ofMinutes(1));
        UUID later = UUID.randomUUID();
        home.primaryHooks().sessionStarted(later, null, SessionSource.LAUNCH);

        assertThat(home.sessionStartDigest().digestFor(next, home.home().root()).previousLimitStop().limit()).isEqualTo(new UsageLimit("session limit", reset));
        assertThat(home.sessionStartDigest().digestFor(later, home.home().root()).previousLimitStop()).isNull();
    }

    @Test
    void endsATurnThatRaisedADecisionAndHandledAWorkersDoneWithoutHoldingTheStop() {
        Worker worker = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queued("fit-lamp", TaskKind.CAPTAIN, "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        streamIn(primary, home.processes().ownId(), true);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "<task-notification>fit-lamp#1 is done</task-notification>", null);
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "The lamp is fitted.");
        home.addTask().add(Intakes.ship("fit-bell", "Fit the brass bell"), Actor.PRIMARY);
        home.raiseDecision().raise(TaskReference.parse("fit-bell"), Cards.card("Which bell?"), Actor.PRIMARY);

        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void endsAPlainTurnThatChangedNoStateWithoutHoldingTheStop() {
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "How does the lamp work?", null);
        home.listenForWakesIn(primary);

        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void holdsAReplyWithoutHeadingsToThreeNumberedAsksOnceInItsTurn() {
        UUID primary = listeningPrimaryPromptedWith(THREE_NUMBERED_ASKS);

        TurnEnd held = home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end();

        assertThat(held).isEqualTo(TurnEnd.LAYS_OUT_THE_REPLY);
        assertThat(held.instruction()).contains("edi heading", "edi-reply");
        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
        assertThat(home.ruleReport().since(TestHome.START).fired()).extracting(fired -> fired.rule()).containsExactly("hook.reply-without-headings");
    }

    @Test
    void endsATurnWhoseReplyToThreeNumberedAsksHoldsARenderedHeading() {
        assertThat(home.primaryHooks().stopping(listeningPrimaryPromptedWith(THREE_NUMBERED_ASKS), PromptId.UNNAMED, HEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void asksForNoHeadingsInTheTurnOfAWakeThatFollowsNumberedAsks() {
        UUID primary = listeningPrimaryPromptedWith(THREE_NUMBERED_ASKS);
        home.primaryHooks().stopping(primary, PromptId.UNNAMED, HEADED);
        home.clock().advance(Duration.ofMinutes(1));
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "<task-notification>fit-lamp#1 is done</task-notification>", null);

        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void readsOnlyTheCaptainsLastMessageForNumberedAsks() {
        UUID primary = listeningPrimaryPromptedWith(THREE_NUMBERED_ASKS);
        home.primaryHooks().stopping(primary, PromptId.UNNAMED, HEADED);
        home.clock().advance(Duration.ofMinutes(1));
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "And the horn?", null);

        assertThat(home.primaryHooks().stopping(primary, PromptId.UNNAMED, UNHEADED).end()).isEqualTo(TurnEnd.ENDS);
    }

    private UUID listeningPrimaryPromptedWith(String message) {
        UUID primary = primaryPromptedWith(message);
        home.listenForWakesIn(primary);
        return primary;
    }

    private UUID primaryPromptedWith(String message) {
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, message, null);
        return primary;
    }

    private void recordAnAnswerThatNeverReachedTheWorker(DecisionNumber number) {
        CaptainAnswer answer = new CaptainAnswer("B", new OptionKey('B'), "", home.clock().now(), AnswerChannel.CONSOLE);
        home.decisions().save(home.decisions().get(number).answered(answer));
    }

    private void streamIn(UUID session, long pid, boolean follows) {
        home.waitForWakes().heard(session, new StreamPoll(UUID.randomUUID(), pid, follows, List.of(), false));
    }

    private static void recordTheStartOneTickLater(TestHome home, UUID session) {
        PrimarySession recorded = home.primarySessionStore().get(session).orElseThrow();
        SessionProcess reused = new SessionProcess(recorded.process().pid(), recorded.process().startTick() + 1);
        home.primarySessionStore().save(recorded.restarted(reused));
    }
}
