package io.github.ythibos.edi.application.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.TurnStop;
import io.github.ythibos.edi.domain.reply.HeadingFrame;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.speech.LongestSpoken;
import io.github.ythibos.edi.domain.speech.SpokenReply;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;

class SpeakFinishedRepliesTest {

    private static final String QUESTION = "How is the lamp?";
    private static final Reply ANSWER = new Reply("The lamp burns bright. The wick is new.");
    private static final String SPOKEN = "The lamp burns bright. The wick is new.";
    private static final String THREE_NUMBERED_ASKS = "1. How is the lamp?\n2. Paint the wall.\n3. Who keeps the bell?";
    private static final Reply HEADED = new Reply(HeadingFrame.TOP + "\n║  1. THE LAMP\n" + HeadingFrame.BOTTOM + "\nIt burns.");
    private static final String WAKE = "<task-notification>fit-lamp#1 is done</task-notification>";

    @TempDir
    private Path directory;

    private TestHome home;
    private RecordingSpeech speech;
    private SpeakFinishedReplies replies;

    @BeforeEach
    void prepareAHomeWithSpeechOn() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    base: main\n");
        speech = new RecordingSpeech(TestHome.START);
        replies = home.speakFinishedReplies(speech);
        home.switchSpeech(speech).switchTo(true);
    }

    @Test
    void speaksThePrimarysAnswerToWhatTheCaptainTypedOnceItsTurnEnds() {
        UUID primary = primaryAsked(QUESTION);

        stopWith(primary, ANSWER);

        assertThat(speech.heard()).containsExactly(SPOKEN);
    }

    @Test
    void speaksNothingWhileSpeechIsOff() {
        home.switchSpeech(speech).switchTo(false);
        UUID primary = primaryAsked(QUESTION);

        stopWith(primary, ANSWER);

        assertThat(speech.heard()).isEmpty();
    }

    @Test
    void speaksNothingOfAHeldStopAndOnlyTheReplyWrittenAgain() {
        UUID primary = primaryAsked(THREE_NUMBERED_ASKS);

        TurnStop held = stopWith(primary, ANSWER);
        stopWith(primary, HEADED);

        assertThat(held.end().holdsTheStop()).isTrue();
        assertThat(speech.heard()).containsExactly(SpokenReply.of(HEADED, LongestSpoken.BY_DEFAULT).words());
    }

    @Test
    void speaksNothingOfAStandbySession() {
        UUID primary = primaryAsked(QUESTION);
        UUID standby = UUID.randomUUID();
        home.primaryHooks().sessionStarted(standby, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(standby, "Is the bell polished?");
        home.primaryHooks().promptSubmitted(primary, QUESTION);

        stopWith(standby, ANSWER);

        assertThat(speech.heard()).isEmpty();
    }

    @Test
    void speaksNothingOfASessionTheCoreDoesNotKnow() {
        stopWith(UUID.randomUUID(), ANSWER);

        assertThat(speech.heard()).isEmpty();
    }

    @Test
    void speaksNothingOfAWakeTurnUnlessEveryTurnIsSpoken() throws IOException {
        UUID primary = primaryAsked(QUESTION);
        stopWith(primary, ANSWER);
        home.clock().advance(Duration.ofMinutes(1));
        home.primaryHooks().promptSubmitted(primary, WAKE);

        stopWith(primary, new Reply("The lamp is fitted."));
        speakEveryTurn();
        stopWith(primary, new Reply("The bell is polished."));

        assertThat(speech.heard()).containsExactly(SPOKEN, "The bell is polished.");
    }

    @Test
    void speaksNothingWhileTheCaptainIsQuietAwayOrGivingADemo() {
        UUID primary = primaryAsked(QUESTION);

        home.changePresence().quiet();
        stopWith(primary, ANSWER);
        home.changePresence().away("Carry on with the lamp while I am out.");
        stopWith(primary, ANSWER);
        home.changePresence().demo();
        stopWith(primary, ANSWER);

        assertThat(speech.heard()).isEmpty();
    }

    @Test
    void speaksNothingOfAReplyWithNoWordsInIt() {
        UUID primary = primaryAsked(QUESTION);

        stopWith(primary, new Reply(""));

        assertThat(speech.heard()).isEmpty();
    }

    @Test
    void stopsTheReplyPlayingWhenTheCaptainTypesAMessageButNotWhenAWakeArrives() {
        replies.messageArrived(WAKE);
        replies.messageArrived("Wait, the horn first.");

        assertThat(speech.heard()).containsExactly(RecordingSpeech.STOPPED);
    }

    private UUID primaryAsked(String message) {
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, message);
        return primary;
    }

    private TurnStop stopWith(UUID session, Reply reply) {
        TurnStop stop = home.primaryHooks().stopping(session, reply);
        replies.turnStopped(stop, reply);
        return stop;
    }

    private void speakEveryTurn() throws IOException {
        Path personal = home.home().personalConfiguration();
        Files.writeString(personal, Files.readString(personal).replace("enabled: true", "enabled: true\n  speaks: every-turn"));
    }
}
