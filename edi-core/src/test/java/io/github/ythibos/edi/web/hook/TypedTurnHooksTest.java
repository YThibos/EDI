package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.ResponseEntity;

import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.reply.HeadingFrame;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.speech.Hearing;
import io.github.ythibos.edi.domain.speech.SpeechChange;
import io.github.ythibos.edi.domain.speech.LongestSpoken;
import io.github.ythibos.edi.domain.speech.SpokenReply;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class TypedTurnHooksTest {

    private static final UUID SESSION = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");
    private static final String TYPED_TURN = "typed-turn";
    private static final String WAKE_TURN = "wake-turn";
    private static final String QUESTION = "How is the lamp?";
    private static final String WAKE = "<task-notification>fit-lamp#1 is done</task-notification>";
    private static final String THREE_NUMBERED_ASKS = "1. How is the lamp?\n2. Paint the wall.\n3. Who keeps the bell?";
    private static final String ANSWER = "The lamp burns bright.";
    private static final String HEADED = HeadingFrame.TOP + "\n║  1. THE LAMP\n" + HeadingFrame.BOTTOM + "\nIt burns.";

    @TempDir
    private Path directory;

    private TestHome home;
    private RecordingSpeech speech;
    private PlayedPrimarySession primary;

    @BeforeEach
    void openAFleetWithSpeechOn() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        speech = new RecordingSpeech(TestHome.START);
        primary = new PlayedPrimarySession(SESSION, home, speech);
        home.changeSpeech(speech).change(SpeechChange.switchingTo(true));
        home.primaryHooks().sessionStarted(SESSION, null, SessionSource.LAUNCH);
    }

    @AfterEach
    void endTheWorkAfterTheAnswers() {
        primary.close();
    }

    @Test
    void speaksTheReplyOfATypedTurnThatTookInAWakeBeforeItsStop() throws Exception {
        primary.prompt(TYPED_TURN, QUESTION);
        primary.prompt(TYPED_TURN, WAKE);

        primary.stop(TYPED_TURN, ANSWER);

        assertThat(speech.spoken()).containsExactly(ANSWER);
        assertThat(home.replyHearings().lastToWhatTheCaptainTyped()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.HANDED_TO_SPEECH));
    }

    @Test
    void speaksTheReplyOfATypedTurnAfterEveryOneOfSeveralWakesItTookIn() throws Exception {
        primary.prompt(TYPED_TURN, QUESTION);
        primary.prompt(TYPED_TURN, WAKE);
        primary.prompt(TYPED_TURN, "<task-notification>Monitor event: the stream expired</task-notification>");

        primary.stop(TYPED_TURN, ANSWER);

        assertThat(speech.spoken()).containsExactly(ANSWER);
    }

    @Test
    void speaksNothingOfTheTurnAWakeStartsAfterTheStopAndSaysItWasNotTyped() throws Exception {
        primary.prompt(TYPED_TURN, QUESTION);
        primary.stop(TYPED_TURN, ANSWER);
        primary.prompt(WAKE_TURN, WAKE);

        primary.stop(WAKE_TURN, "The lamp is fitted.");

        assertThat(speech.spoken()).containsExactly(ANSWER);
        assertThat(home.replyHearings().lastOther()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.KIND_NOT_CHOSEN));
    }

    @Test
    void speaksTheReplyOfAWakeTurnTheCaptainTypedInto() throws Exception {
        primary.prompt(WAKE_TURN, WAKE);
        primary.prompt(WAKE_TURN, "Wait, the lamp first.");

        primary.stop(WAKE_TURN, ANSWER);

        assertThat(speech.spoken()).containsExactly(ANSWER);
    }

    @Test
    void speaksTheFirstReplyHeldForTheWaitOfATypedTurnThatTookInAWake() throws Exception {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        primary.prompt(TYPED_TURN, QUESTION);

        ResponseEntity<String> held = primary.stopWithoutWaiting(TYPED_TURN, ANSWER);
        primary.prompt(TYPED_TURN, WAKE);
        primary.stop(TYPED_TURN, "Started the wake stream.");

        assertThat(held.getBody()).contains("\"decision\":\"block\"");
        assertThat(speech.spoken()).containsExactly(ANSWER);
    }

    @Test
    void speaksTheReplyToAMessageTheCaptainTypedIntoAWakeTurnHeldForTheWait() throws Exception {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        primary.prompt(WAKE_TURN, WAKE);
        ResponseEntity<String> held = primary.stopWithoutWaiting(WAKE_TURN, "A worker is done.");

        primary.prompt(WAKE_TURN, QUESTION);
        primary.stop(WAKE_TURN, ANSWER);

        assertThat(held.getBody()).contains("\"decision\":\"block\"");
        assertThat(speech.spoken()).containsExactly(ANSWER);
    }

    @Test
    void holdsTheStopOfATypedTurnThatTookInAWakeForTheHeadingsItsReplyLacks() throws Exception {
        primary.prompt(TYPED_TURN, THREE_NUMBERED_ASKS);
        primary.prompt(TYPED_TURN, WAKE);

        ResponseEntity<String> held = primary.stopWithoutWaiting(TYPED_TURN, ANSWER);
        primary.stop(TYPED_TURN, HEADED);

        assertThat(held.getBody()).contains("\"decision\":\"block\"");
        assertThat(speech.spoken()).containsExactly(SpokenReply.of(new Reply(HEADED), LongestSpoken.BY_DEFAULT).words());
    }

    @Test
    void doesNotMakeAWakeTurnTypedBecauseATypedTurnBeforeItEndedWithoutAStop() throws Exception {
        primary.prompt(TYPED_TURN, QUESTION);
        home.clock().advance(Duration.ofMinutes(1));
        primary.prompt(WAKE_TURN, WAKE);

        primary.stop(WAKE_TURN, "The lamp is fitted.");

        assertThat(speech.spoken()).isEmpty();
        assertThat(home.replyHearings().lastOther()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.KIND_NOT_CHOSEN));
    }

    @Test
    void speaksNothingOfAStopForATurnNoPromptAnnouncedAfterATypedTurnEnded() throws Exception {
        primary.prompt(TYPED_TURN, QUESTION);
        primary.stop(TYPED_TURN, ANSWER);

        primary.stop("shell-command-turn", "The console is open.");

        assertThat(speech.spoken()).containsExactly(ANSWER);
        assertThat(home.replyHearings().lastOther()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.KIND_NOT_CHOSEN));
    }

    @Test
    void startsATurnAtEveryPromptWhenTheHooksCarryNoPromptId() throws Exception {
        primary.prompt(null, QUESTION);
        primary.prompt(null, WAKE);

        primary.stop(null, ANSWER);

        assertThat(speech.spoken()).isEmpty();
        assertThat(home.replyHearings().lastOther()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.KIND_NOT_CHOSEN));
    }

    @Test
    void namesTheQuietnessThatKeptTheReplyToATypedMessageSilent() throws Exception {
        primary.prompt(TYPED_TURN, QUESTION);
        home.changePresence().quiet();

        primary.stop(TYPED_TURN, ANSWER);

        assertThat(speech.spoken()).isEmpty();
        assertThat(home.replyHearings().lastToWhatTheCaptainTyped()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.CAPTAIN_QUIET));
    }
}
