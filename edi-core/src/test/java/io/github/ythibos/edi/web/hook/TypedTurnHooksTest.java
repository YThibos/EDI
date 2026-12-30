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
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.ythibos.edi.application.wake.StreamPoll;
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
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.access.Caller;
import tools.jackson.databind.json.JsonMapper;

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
    private AfterTheAnswer afterTheAnswer;
    private HookController controller;

    @BeforeEach
    void openAFleetWithSpeechOn() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        speech = new RecordingSpeech(TestHome.START);
        afterTheAnswer = new AfterTheAnswer();
        controller = new HookController(home.workerHooks(), home.reportReview(), home.primaryHooks(), home.guardToolCall(), new MessageNotes(List.of()),
                null, home.sessionStartDigest(), PresenterFixtures.sessionStartDigestText(), home.undeliveredAnswers(), home.speakFinishedReplies(speech),
                home.checkTheExchange(), afterTheAnswer, new JsonMapper());
        home.changeSpeech(speech).change(SpeechChange.switchingTo(true));
        home.primaryHooks().sessionStarted(SESSION, null, SessionSource.LAUNCH);
    }

    @AfterEach
    void endTheWorkAfterTheAnswers() {
        afterTheAnswer.close();
    }

    @Test
    void speaksTheReplyOfATypedTurnThatTookInAWakeBeforeItsStop() throws Exception {
        prompt(TYPED_TURN, QUESTION);
        prompt(TYPED_TURN, WAKE);

        stop(TYPED_TURN, ANSWER);

        assertThat(speech.heard()).containsExactly(ANSWER);
        assertThat(home.replyHearings().lastToWhatTheCaptainTyped()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.HANDED_TO_SPEECH));
    }

    @Test
    void speaksTheReplyOfATypedTurnAfterEveryOneOfSeveralWakesItTookIn() throws Exception {
        prompt(TYPED_TURN, QUESTION);
        prompt(TYPED_TURN, WAKE);
        prompt(TYPED_TURN, "<task-notification>Monitor event: the stream expired</task-notification>");

        stop(TYPED_TURN, ANSWER);

        assertThat(speech.heard()).containsExactly(ANSWER);
    }

    @Test
    void speaksNothingOfTheTurnAWakeStartsAfterTheStopAndSaysItWasNotTyped() throws Exception {
        prompt(TYPED_TURN, QUESTION);
        stop(TYPED_TURN, ANSWER);
        prompt(WAKE_TURN, WAKE);

        stop(WAKE_TURN, "The lamp is fitted.");

        assertThat(speech.heard()).containsExactly(ANSWER);
        assertThat(home.replyHearings().lastOther()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.TURN_NOT_TYPED));
    }

    @Test
    void speaksTheReplyOfAWakeTurnTheCaptainTypedInto() throws Exception {
        prompt(WAKE_TURN, WAKE);
        prompt(WAKE_TURN, "Wait, the lamp first.");

        stop(WAKE_TURN, ANSWER);

        assertThat(speech.heard()).containsExactly(ANSWER);
    }

    @Test
    void speaksTheFirstReplyHeldForTheWaitOfATypedTurnThatTookInAWake() throws Exception {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        prompt(TYPED_TURN, QUESTION);

        ResponseEntity<String> held = stopWithoutWaiting(TYPED_TURN, ANSWER);
        prompt(TYPED_TURN, WAKE);
        home.waitForWakes().heard(SESSION, new StreamPoll(UUID.randomUUID(), home.processes().ownId(), true, List.of(), false));
        stop(TYPED_TURN, "Started the wake stream.");

        assertThat(held.getBody()).contains("\"decision\":\"block\"");
        assertThat(speech.heard()).containsExactly(ANSWER);
    }

    @Test
    void speaksTheReplyToAMessageTheCaptainTypedIntoAWakeTurnHeldForTheWait() throws Exception {
        WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
        prompt(WAKE_TURN, WAKE);
        ResponseEntity<String> held = stopWithoutWaiting(WAKE_TURN, "A worker is done.");

        prompt(WAKE_TURN, QUESTION);
        home.waitForWakes().heard(SESSION, new StreamPoll(UUID.randomUUID(), home.processes().ownId(), true, List.of(), false));
        stop(WAKE_TURN, ANSWER);

        assertThat(held.getBody()).contains("\"decision\":\"block\"");
        assertThat(speech.heard()).containsExactly(ANSWER);
    }

    @Test
    void holdsTheStopOfATypedTurnThatTookInAWakeForTheHeadingsItsReplyLacks() throws Exception {
        prompt(TYPED_TURN, THREE_NUMBERED_ASKS);
        prompt(TYPED_TURN, WAKE);

        ResponseEntity<String> held = stopWithoutWaiting(TYPED_TURN, ANSWER);
        stop(TYPED_TURN, HEADED);

        assertThat(held.getBody()).contains("\"decision\":\"block\"");
        assertThat(speech.heard()).containsExactly(SpokenReply.of(new Reply(HEADED), LongestSpoken.BY_DEFAULT).words());
    }

    @Test
    void doesNotMakeAWakeTurnTypedBecauseATypedTurnBeforeItEndedWithoutAStop() throws Exception {
        prompt(TYPED_TURN, QUESTION);
        home.clock().advance(Duration.ofMinutes(1));
        prompt(WAKE_TURN, WAKE);

        stop(WAKE_TURN, "The lamp is fitted.");

        assertThat(speech.heard()).isEmpty();
        assertThat(home.replyHearings().lastOther()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.TURN_NOT_TYPED));
    }

    @Test
    void speaksNothingOfAStopForATurnNoPromptAnnouncedAfterATypedTurnEnded() throws Exception {
        prompt(TYPED_TURN, QUESTION);
        stop(TYPED_TURN, ANSWER);

        stop("shell-command-turn", "The console is open.");

        assertThat(speech.heard()).containsExactly(ANSWER);
        assertThat(home.replyHearings().lastOther()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.TURN_NOT_TYPED));
    }

    @Test
    void startsATurnAtEveryPromptWhenTheHooksCarryNoPromptId() throws Exception {
        prompt(null, QUESTION);
        prompt(null, WAKE);

        stop(null, ANSWER);

        assertThat(speech.heard()).isEmpty();
        assertThat(home.replyHearings().lastOther()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.TURN_NOT_TYPED));
    }

    @Test
    void namesTheQuietnessThatKeptTheReplyToATypedMessageSilent() throws Exception {
        prompt(TYPED_TURN, QUESTION);
        home.changePresence().quiet();

        stop(TYPED_TURN, ANSWER);

        assertThat(speech.heard()).isEmpty();
        assertThat(home.replyHearings().lastToWhatTheCaptainTyped()).hasValueSatisfying(reply -> assertThat(reply.hearing()).isEqualTo(Hearing.CAPTAIN_QUIET));
    }

    private void prompt(String promptId, String text) throws IOException {
        controller.hook("user-prompt-submit", new JsonMapper().readTree(payload(promptId, "prompt", text)), new Caller.Primary(SESSION), null, null, null,
                new MockHttpServletRequest("POST", "/api/hooks/user-prompt-submit"));
    }

    private void stop(String promptId, String reply) throws Exception {
        stopWithoutWaiting(promptId, reply);
        home.replyHearings().nextKept();
    }

    private ResponseEntity<String> stopWithoutWaiting(String promptId, String reply) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/stop");
        ResponseEntity<String> answered = controller.hook("stop", new JsonMapper().readTree(payload(promptId, "last_assistant_message", reply)),
                new Caller.Primary(SESSION), null, null, null, request);
        afterTheAnswer.afterCompletion(request, new MockHttpServletResponse(), controller, null);
        return answered;
    }

    private static String payload(String promptId, String field, String text) {
        JsonMapper json = new JsonMapper();
        var payload = json.createObjectNode().put("session_id", SESSION.toString()).put(field, text);
        if (promptId != null) {
            payload.put("prompt_id", promptId);
        }
        return json.writeValueAsString(payload);
    }
}
