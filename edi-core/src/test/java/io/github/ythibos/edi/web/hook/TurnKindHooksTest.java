package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.ResponseEntity;

import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.TurnKind;
import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.domain.speech.Hearing;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.testing.CapturedLogs;
import io.github.ythibos.edi.testing.PromptShapes;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WakeNotifications;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class TurnKindHooksTest {

    private static final UUID SESSION = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");
    private static final String TURN = "turn";
    private static final String NEXT_TURN = "next-turn";
    private static final String QUESTION = "How is the lamp?";
    private static final String THREE_NUMBERED_ASKS = "1. How is the lamp?\n2. Paint the wall.\n3. Who keeps the bell?";
    private static final String ANSWER = "The lamp burns bright.";
    private static final String NEWS = "The ladder is short.";
    private static final String EVERY_KIND = "[typed, worker-needs-you, worker-done, other-news, follow-up, upkeep]";

    @TempDir
    private Path directory;

    private TestHome home;
    private RecordingSpeech speech;
    private WakeNotifications wakes;
    private PlayedPrimarySession primary;

    @BeforeEach
    void openAFleet() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        speech = new RecordingSpeech(TestHome.START);
        wakes = WakeNotifications.aboutANewTaskOn(home);
        primary = new PlayedPrimarySession(SESSION, home, speech);
        home.primaryHooks().sessionStarted(SESSION, null, SessionSource.LAUNCH);
    }

    @AfterEach
    void endTheWorkAfterTheAnswers() {
        primary.close();
    }

    @ParameterizedTest
    @EnumSource(value = TurnKind.class, names = {"WORKER_NEEDS_YOU", "WORKER_DONE", "OTHER_NEWS", "UPKEEP"})
    void givesATurnAWakeStartsTheKindOfTheWakeItsDigestNames(TurnKind kind) throws Exception {
        primary.prompt(TURN, wakes.of(kind));

        assertThat(turnKind()).isEqualTo(kind);
    }

    @Test
    void givesATurnOfSeveralWakesTheKindOfTheMostPressingOne() throws Exception {
        primary.prompt(TURN, wakes.of(TurnKind.UPKEEP, TurnKind.OTHER_NEWS, TurnKind.WORKER_DONE));

        assertThat(turnKind()).isEqualTo(TurnKind.WORKER_DONE);
    }

    @ParameterizedTest
    @ValueSource(strings = {PromptShapes.BACKGROUND_COMMAND, PromptShapes.SUBAGENT_REPORT, PromptShapes.USAGE_LIMIT_CONTINUATION})
    void countsWhatThePrimaryStartedItselfAsAFollowUp(String prompt) throws Exception {
        primary.prompt(TURN, prompt);

        assertThat(turnKind()).isEqualTo(TurnKind.FOLLOW_UP);
    }

    @ParameterizedTest
    @ValueSource(strings = {PromptShapes.MONITOR_EXPIRY, PromptShapes.MONITOR_STREAM_ENDED, PromptShapes.WAKE})
    void countsTheEndOfTheWakeStreamAndADigestOfUnknownWakesAsUpkeep(String prompt) throws Exception {
        primary.prompt(TURN, prompt);

        assertThat(turnKind()).isEqualTo(TurnKind.UPKEEP);
    }

    @ParameterizedTest
    @EnumSource(value = RecordedSource.class, names = {"SCHEDULED_TASK", "NOT_YET_WRITTEN"})
    void countsATimerAsAFollowUpWheneverItsSourceIsKnown(RecordedSource atItsHook) throws Exception {
        home.runtime().transcriptRecordsTheNextPromptAs(atItsHook);
        home.primaryHooks().promptSubmitted(SESSION, null, new PromptId(TURN), QUESTION, "/claude/session.jsonl");
        home.runtime().transcriptHoldsTheEntryOfTheMessage(QUESTION, RecordedSource.SCHEDULED_TASK);

        home.primaryHooks().messagesSettled(SESSION, "/claude/session.jsonl");

        assertThat(turnKind()).isEqualTo(TurnKind.FOLLOW_UP);
    }

    @Test
    void raisesTheKindOfATurnAndNeverLowersIt() throws Exception {
        primary.prompt(TURN, PromptShapes.MONITOR_EXPIRY);
        primary.prompt(TURN, wakes.of(TurnKind.WORKER_DONE));
        TurnKind raised = turnKind();
        primary.prompt(TURN, wakes.of(TurnKind.OTHER_NEWS));

        assertThat(raised).isEqualTo(TurnKind.WORKER_DONE);
        assertThat(turnKind()).isEqualTo(TurnKind.WORKER_DONE);
    }

    @Test
    void readsTheReplyToTheMorePressingWakeATurnTookInAfterItsStopWasHeld() throws Exception {
        speaking("[worker-needs-you]");
        primary.prompt(TURN, PromptShapes.MONITOR_EXPIRY);
        ResponseEntity<String> held = primary.stopWithoutWaiting(TURN, "Nothing waits.");
        primary.prompt(TURN, wakes.of(TurnKind.WORKER_NEEDS_YOU));

        primary.stop(TURN, NEWS);

        assertThat(held.getBody()).contains("\"decision\":\"block\"");
        assertThat(speech.spoken()).containsExactly(NEWS);
    }

    @Test
    void keepsTheKindOfARunningTurnAcrossARestartOfTheCore() throws Exception {
        speaking("[worker-needs-you]");
        primary.prompt(TURN, wakes.of(TurnKind.WORKER_NEEDS_YOU));
        primary.close();
        home = home.restarted();
        primary = new PlayedPrimarySession(SESSION, home, speech);

        HeardReply judged = primary.stop(TURN, NEWS);

        assertThat(judged.kind()).isEqualTo(TurnKind.WORKER_NEEDS_YOU);
        assertThat(speech.spoken()).containsExactly(NEWS);
    }

    @Test
    void readsOnlyTheRepliesToWhatTheCaptainTypedWithoutAChoice() throws Exception {
        home.writing("config/personal.yaml", "speech:\n  enabled: true\n");
        primary.prompt(TURN, QUESTION);
        primary.stop(TURN, ANSWER);

        for (TurnKind kind : List.of(TurnKind.WORKER_NEEDS_YOU, TurnKind.WORKER_DONE, TurnKind.OTHER_NEWS, TurnKind.UPKEEP)) {
            primary.prompt(kind.word(), wakes.of(kind));
            assertThat(primary.stop(kind.word(), NEWS).hearing()).isEqualTo(Hearing.KIND_NOT_CHOSEN);
        }

        assertThat(speech.spoken()).containsExactly(ANSWER);
    }

    @Test
    void readsARepliesKindOnlyWhenItIsChosen() throws Exception {
        speaking("[worker-done, upkeep]");

        primary.prompt(TURN, wakes.of(TurnKind.WORKER_DONE));
        primary.stop(TURN, NEWS);
        primary.prompt(NEXT_TURN, QUESTION);
        HeardReply typed = primary.stop(NEXT_TURN, ANSWER);

        assertThat(speech.spoken()).containsExactly(NEWS);
        assertThat(typed.hearing()).isEqualTo(Hearing.KIND_NOT_CHOSEN);
    }

    @Test
    void readsNoReplyOfAChosenKindWhileTheCaptainIsQuietAwayOrGivingADemo() throws Exception {
        speaking(EVERY_KIND);
        primary.prompt(TURN, wakes.of(TurnKind.WORKER_DONE));

        home.changePresence().quiet();
        HeardReply quiet = primary.stop(TURN, NEWS);
        home.changePresence().away("Carry on with the lamp while I am out.");
        HeardReply away = primary.stop(TURN, NEWS);
        home.changePresence().demo();
        HeardReply demo = primary.stop(TURN, NEWS);

        assertThat(List.of(quiet.hearing(), away.hearing(), demo.hearing())).containsExactly(Hearing.CAPTAIN_QUIET, Hearing.CAPTAIN_AWAY, Hearing.DEMO_HOLDS);
        assertThat(speech.spoken()).isEmpty();
    }

    @Test
    void asksNoHeadingsOfAReplyToAWakeWhateverIsChosen() throws Exception {
        speaking(EVERY_KIND);
        primary.prompt(TURN, THREE_NUMBERED_ASKS);
        primary.prompt(NEXT_TURN, wakes.of(TurnKind.WORKER_NEEDS_YOU));

        primary.stop(NEXT_TURN, NEWS);

        assertThat(speech.spoken()).containsExactly(NEWS);
    }

    @Test
    void asksTheHeadingsOfAReplyToATypedMessageAlsoWhenItIsNotReadAloud() throws Exception {
        speaking("[upkeep]");
        home.listenForWakesIn(SESSION);
        primary.prompt(TURN, THREE_NUMBERED_ASKS);

        ResponseEntity<String> held = primary.stopWithoutWaiting(TURN, ANSWER);

        assertThat(held.getBody()).contains("\"decision\":\"block\"", "no rendered heading");
    }

    @Test
    void countsASitrepShownInAWakeTurnAsNoLookOfTheCaptainWhateverIsChosen() throws Exception {
        speaking(EVERY_KIND);
        primary.prompt(TURN, wakes.of(TurnKind.WORKER_NEEDS_YOU));
        home.primaryHooks().sitrepShown(SESSION);
        boolean lookedInAWakeTurn = home.captainsLooks().latest().isPresent();

        primary.prompt(NEXT_TURN, QUESTION);
        home.primaryHooks().sitrepShown(SESSION);

        assertThat(lookedInAWakeTurn).isFalse();
        assertThat(home.captainsLooks().latest()).isPresent();
    }

    @Test
    void makesTheTurnTheCaptainsWhenTheCaptainAnswersADialogInIt() throws Exception {
        home.writing("config/personal.yaml", "speech:\n  enabled: true\n");
        primary.prompt(TURN, THREE_NUMBERED_ASKS);
        home.clock().advance(Duration.ofMinutes(1));
        primary.prompt(NEXT_TURN, wakes.of(TurnKind.WORKER_NEEDS_YOU));
        primary.answerADialog(NEXT_TURN, "Brass or oil?", "Brass");

        HeardReply judged = primary.stop(NEXT_TURN, ANSWER);

        assertThat(judged.kind()).isEqualTo(TurnKind.TYPED);
        assertThat(speech.spoken()).containsExactly(ANSWER);
    }

    @Test
    void makesATurnNoPromptAnnouncedTheCaptainsWhenTheCaptainAnswersADialogInIt() throws Exception {
        home.writing("config/personal.yaml", "speech:\n  enabled: true\n");
        primary.prompt(TURN, PromptShapes.MONITOR_EXPIRY);
        primary.answerADialog("shell-command-turn", "Brass or oil?", "Brass");

        primary.stop("shell-command-turn", ANSWER);

        assertThat(speech.spoken()).containsExactly(ANSWER);
    }

    @Test
    void stopsTheReadingOnlyForAMessageTheCaptainTyped() throws Exception {
        speaking(EVERY_KIND);
        primary.prompt(TURN, wakes.of(TurnKind.WORKER_NEEDS_YOU));
        primary.stop(TURN, NEWS);
        List<String> heardAfterAWake = speech.heard();

        primary.prompt(NEXT_TURN, QUESTION);
        primary.stop(NEXT_TURN, ANSWER);

        assertThat(heardAfterAWake).containsExactly(NEWS);
        assertThat(speech.heard()).containsExactly(NEWS, RecordingSpeech.STOPPED, ANSWER);
    }

    @Test
    void readsNoReplyOfAnotherKindWhileAReplyIsBeingRead() throws Exception {
        speaking(EVERY_KIND);
        primary.prompt(TURN, QUESTION);
        primary.stop(TURN, ANSWER);
        speech.enters(SpeechCondition.SPEAKING);
        primary.prompt(NEXT_TURN, wakes.of(TurnKind.WORKER_NEEDS_YOU));

        HeardReply duringTheReading = primary.stop(NEXT_TURN, NEWS);
        speech.enters(SpeechCondition.IDLE);
        HeardReply afterTheReading = primary.stop(NEXT_TURN, NEWS);

        assertThat(duringTheReading.hearing()).isEqualTo(Hearing.ANOTHER_REPLY_BEING_READ);
        assertThat(afterTheReading.hearing()).isEqualTo(Hearing.HANDED_TO_SPEECH);
        assertThat(speech.heard()).containsExactly(RecordingSpeech.STOPPED, ANSWER, NEWS);
    }

    @Test
    void readsTheReplyToWhatTheCaptainTypedAlsoWhileAReplyIsBeingRead() throws Exception {
        speaking(EVERY_KIND);
        speech.enters(SpeechCondition.SPEAKING);
        primary.prompt(TURN, QUESTION);

        primary.stop(TURN, ANSWER);

        assertThat(speech.spoken()).containsExactly(ANSWER);
    }

    @Test
    void readsNothingOfAHeldStopOfAChosenKind() throws Exception {
        speaking(EVERY_KIND);
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("hang-bell", "harness", "HRN-4"), CategoryId.IMPLEMENTATION);
        primary.prompt(TURN, wakes.of(TurnKind.WORKER_DONE));

        primary.stopWithoutWaiting(TURN, NEWS);
        primary.stop(TURN, "Started the wake stream.");

        assertThat(speech.spoken()).containsExactly(NEWS);
    }

    @Test
    void writesNoTextOfAReplyOrAMessageToALog() throws Exception {
        speaking("[worker-done]");
        try (CapturedLogs logs = CapturedLogs.ofEveryLogger()) {
            primary.prompt(TURN, QUESTION);
            primary.stop(TURN, ANSWER);
            primary.prompt(NEXT_TURN, wakes.of(TurnKind.WORKER_DONE));
            primary.stop(NEXT_TURN, NEWS);

            assertThat(logs.lines()).noneMatch(line -> line.contains(QUESTION) || line.contains(ANSWER) || line.contains(NEWS));
        }
        assertThat(home.primarySessionStore().get(SESSION).orElseThrow().turn().answer()).isNull();
    }

    private void speaking(String kinds) throws IOException {
        home.writing("config/personal.yaml", "speech:\n  enabled: true\n  speaks: " + kinds + "\n");
    }

    private TurnKind turnKind() {
        return home.primarySessionStore().get(SESSION).orElseThrow().turnKind();
    }
}
