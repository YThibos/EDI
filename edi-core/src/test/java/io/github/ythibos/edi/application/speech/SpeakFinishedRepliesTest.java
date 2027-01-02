package io.github.ythibos.edi.application.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.TurnEnd;
import io.github.ythibos.edi.domain.primary.TurnStop;
import io.github.ythibos.edi.domain.reply.HeadingFrame;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.EffectCharacter;
import io.github.ythibos.edi.domain.speech.Hearing;
import io.github.ythibos.edi.domain.speech.LongestSpoken;
import io.github.ythibos.edi.domain.speech.SpeechChange;
import io.github.ythibos.edi.domain.speech.SpeechVoice;
import io.github.ythibos.edi.domain.speech.SpokenReply;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

class SpeakFinishedRepliesTest {

    private static final String QUESTION = "How is the lamp?";
    private static final Reply ANSWER = new Reply("The lamp burns bright. The wick is new.");
    private static final String SPOKEN = "The lamp burns bright. The wick is new.";
    private static final String THREE_NUMBERED_ASKS = "1. How is the lamp?\n2. Paint the wall.\n3. Who keeps the bell?";
    private static final Reply HEADED = new Reply(HeadingFrame.TOP + "\n║  1. THE LAMP\n" + HeadingFrame.BOTTOM + "\nIt burns.");
    private static final Reply CLOSING_LINE = new Reply("Started the wake stream.");
    private static final String WAKE = "<task-notification>fit-lamp#1 is done</task-notification>";

    @TempDir
    private Path directory;

    private TestHome home;
    private RecordingSpeech speech;
    private SpeakFinishedReplies replies;

    @BeforeEach
    void prepareAHomeWithSpeechOn() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        speech = new RecordingSpeech(TestHome.START);
        replies = home.speakFinishedReplies(speech);
        home.changeSpeech(speech).change(SpeechChange.switchingTo(true));
    }

    @Test
    void speaksThePrimarysAnswerToWhatTheCaptainTypedOnceItsTurnEnds() {
        UUID primary = primaryAsked(QUESTION);

        stopWith(primary, ANSWER);

        assertThat(speech.heard()).containsExactly(SPOKEN);
        assertThat(speech.deliveries()).containsExactly(Delivery.SETTLED);
    }

    @Test
    void speaksTheNextReplyInTheDeliveryLastKept() {
        home.changeSpeech(speech).change(SpeechChange.parse(Optional.empty(), List.of("voice", "bf_lily", "speed", "1.1", "longestSpoken", "100")));
        UUID primary = primaryAsked(QUESTION);

        stopWith(primary, ANSWER);

        Delivery kept = new Delivery(SpeechVoice.BF_LILY, 1.1, 1.7, -2, 1.5, EffectCharacter.ROOM, new LongestSpoken(100));
        assertThat(speech.deliveries()).containsExactly(kept);
        assertThat(speech.heard()).containsExactly(SpokenReply.of(ANSWER, kept.longest()).words());
    }

    @Test
    void speaksNothingWhileSpeechIsOff() {
        home.changeSpeech(speech).change(SpeechChange.switchingTo(false));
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
    void speaksTheAnswerOfATurnHeldForTheWaitAndNotItsClosingLine() {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        UUID primary = primaryNotListeningAsked(QUESTION);

        TurnStop held = stopWith(primary, ANSWER);
        home.listenForWakesIn(primary);
        stopWith(primary, CLOSING_LINE);

        assertThat(held.end()).isEqualTo(TurnEnd.STARTS_THE_WAIT);
        assertThat(speech.heard()).containsExactly(SPOKEN);
    }

    @Test
    void speaksTheAnswerOfAnIdleTurnHeldForItsMissingWakeStreamAndNotItsClosingLine() {
        UUID primary = primaryNotListeningAsked(QUESTION);

        TurnStop held = stopWith(primary, ANSWER);
        home.listenForWakesIn(primary);
        stopWith(primary, CLOSING_LINE);

        assertThat(held.end()).isEqualTo(TurnEnd.LISTENS_WHILE_IDLE);
        assertThat(speech.heard()).containsExactly(SPOKEN);
    }

    @Test
    void speaksTheReplyWrittenAgainWhenItsTurnIsThenHeldForTheWait() {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        UUID primary = primaryNotListeningAsked(THREE_NUMBERED_ASKS);

        TurnStop laidOut = stopWith(primary, ANSWER);
        TurnStop waited = stopWith(primary, HEADED);
        home.listenForWakesIn(primary);
        stopWith(primary, CLOSING_LINE);

        assertThat(List.of(laidOut.end(), waited.end())).containsExactly(TurnEnd.LAYS_OUT_THE_REPLY, TurnEnd.STARTS_THE_WAIT);
        assertThat(speech.heard()).containsExactly(SpokenReply.of(HEADED, LongestSpoken.BY_DEFAULT).words());
    }

    @Test
    void speaksNothingOfAStandbySession() {
        UUID primary = primaryAsked(QUESTION);
        UUID standby = UUID.randomUUID();
        home.primaryHooks().sessionStarted(standby, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(standby, null, PromptId.UNNAMED, "Is the bell polished?", null);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, QUESTION, null);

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
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, WAKE, null);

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
    void keepsWhyEachReplyToATypedMessageWasNotReadAloud() throws InterruptedException {
        UUID primary = primaryAsked(QUESTION);

        home.changePresence().quiet();
        stopWith(primary, ANSWER);
        home.changePresence().away("Carry on with the lamp while I am out.");
        stopWith(primary, ANSWER);
        home.changePresence().demo();
        stopWith(primary, ANSWER);
        home.changeSpeech(speech).change(SpeechChange.switchingTo(false));
        stopWith(primary, ANSWER);

        assertThat(keptHearings(4)).containsExactly(Hearing.CAPTAIN_QUIET, Hearing.CAPTAIN_AWAY, Hearing.DEMO_HOLDS, Hearing.SPEECH_OFF);
        assertThat(home.changeSpeech(speech).inForce().lastToWhatTheCaptainTyped()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.SPEECH_OFF));
        assertThat(home.changeSpeech(speech).inForce().lastOther()).isEmpty();
    }

    @Test
    void keepsThatTheReplyToATypedMessageHadNoWordsAndThatAWakeTurnWasNotTyped() throws InterruptedException {
        UUID primary = primaryAsked(QUESTION);
        stopWith(primary, new Reply(""));
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, WAKE, null);

        stopWith(primary, ANSWER);

        assertThat(keptHearings(2)).containsExactly(Hearing.REPLY_WITHOUT_WORDS, Hearing.KIND_NOT_CHOSEN);
    }

    @Test
    void keepsNothingOfAHeldStopOrOfAStopOfAStandbySession() {
        UUID primary = primaryAsked(THREE_NUMBERED_ASKS);
        UUID standby = UUID.randomUUID();
        home.primaryHooks().sessionStarted(standby, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(standby, null, PromptId.UNNAMED, "Is the bell polished?", null);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, THREE_NUMBERED_ASKS, null);

        TurnStop held = stopWith(primary, ANSWER);
        stopWith(standby, ANSWER);

        assertThat(held.end().holdsTheStop()).isTrue();
        assertThat(home.changeSpeech(speech).inForce().lastToWhatTheCaptainTyped()).isEmpty();
        assertThat(home.changeSpeech(speech).inForce().lastOther()).isEmpty();
    }

    @Test
    void speaksNothingOfAReplyWithNoWordsInIt() {
        UUID primary = primaryAsked(QUESTION);

        stopWith(primary, new Reply(""));

        assertThat(speech.heard()).isEmpty();
    }

    @Test
    void stopsTheReplyPlayingWhenTheCaptainTypesAMessageButNotWhenAWakeArrives() {
        replies.messageArrived(new Prompt(WAKE, RecordedSource.ANOTHER_SOURCE));
        replies.messageArrived(new Prompt("Wait, the horn first.", RecordedSource.TYPED_BY_A_PERSON));

        assertThat(speech.heard()).containsExactly(RecordingSpeech.STOPPED);
    }

    private List<Hearing> keptHearings(int count) throws InterruptedException {
        List<Hearing> kept = new ArrayList<>();
        for (int judged = 0; judged < count; judged++) {
            kept.add(home.replyHearings().nextKept().hearing());
        }
        return kept;
    }

    private UUID primaryAsked(String message) {
        UUID primary = primaryNotListeningAsked(message);
        home.listenForWakesIn(primary);
        return primary;
    }

    private UUID primaryNotListeningAsked(String message) {
        UUID primary = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, message, null);
        return primary;
    }

    private TurnStop stopWith(UUID session, Reply reply) {
        TurnStop stop = home.primaryHooks().stopping(session, PromptId.UNNAMED, reply);
        replies.turnStopped(stop);
        return stop;
    }

    private void speakEveryTurn() throws IOException {
        Path personal = home.home().personalConfiguration();
        Files.writeString(personal, Files.readString(personal).replace("enabled: true", "enabled: true\n  speaks: every-turn"));
    }
}
