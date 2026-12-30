package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.SpeechChange;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenReply;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.PromptShapes;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.access.Caller;
import tools.jackson.databind.json.JsonMapper;

@Tag("adapter")
class PromptOriginTest {

    private static final UUID HOLDER = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");
    private static final UUID STANDBY = UUID.fromString("1c9a4e72-5d08-4f3b-b6a1-8e2d7c0f4a15");
    private static final String TYPED = "Is the lamp lit?";
    private static final String FOREIGN_REPLY = "The lamp is lit, said the foreign prompt.";
    private static final String TYPED_REPLY = "The lamp is lit.";

    @TempDir
    private Path directory;

    private TestHome home;
    private Witness speech;
    private AfterTheAnswer afterTheAnswer;
    private HookController controller;

    @BeforeEach
    void openAFleetWithSpeechOnAndTwoPrimarySessions() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        speech = new Witness();
        afterTheAnswer = new AfterTheAnswer();
        controller = new HookController(home.workerHooks(), home.reportReview(), home.primaryHooks(), home.guardToolCall(), new MessageNotes(List.of()), null,
                home.sessionStartDigest(), PresenterFixtures.sessionStartDigestText(), home.undeliveredAnswers(), home.speakFinishedReplies(speech),
                home.checkTheExchange(), afterTheAnswer, new JsonMapper());
        home.changeSpeech(speech).change(SpeechChange.switchingTo(true));
        home.primaryHooks().sessionStarted(HOLDER, null, SessionSource.LAUNCH);
        home.primaryHooks().sessionStarted(STANDBY, null, SessionSource.LAUNCH);
    }

    @AfterEach
    void endTheWorkAfterTheAnswers() {
        afterTheAnswer.close();
    }

    @ParameterizedTest
    @ValueSource(strings = { PromptShapes.SUBAGENT_REPORT, PromptShapes.ANOTHER_SESSIONS_MESSAGE, PromptShapes.USAGE_LIMIT_CONTINUATION })
    void recordsNoMessageOfTheCaptainAndCountsNoEvidenceOfHisWord(String foreign) throws Exception {
        submit(HOLDER, foreign);

        assertThat(home.captainMessages().sentIn(HOLDER).lastTyped()).isEmpty();
        assertThat(home.captainMessages().sentIn(HOLDER).typed(foreign)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { PromptShapes.SUBAGENT_REPORT, PromptShapes.ANOTHER_SESSIONS_MESSAGE, PromptShapes.USAGE_LIMIT_CONTINUATION })
    void movesNoPresenceOfTheCaptain(String foreign) throws Exception {
        home.changePresence().quiet();

        submit(HOLDER, foreign);

        assertThat(home.presenceQuery().current().isPresent()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { PromptShapes.SUBAGENT_REPORT, PromptShapes.ANOTHER_SESSIONS_MESSAGE, PromptShapes.USAGE_LIMIT_CONTINUATION })
    void claimsNoRoleForTheSessionItArrivesIn(String foreign) throws Exception {
        submit(STANDBY, foreign);

        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(HOLDER));
    }

    @ParameterizedTest
    @ValueSource(strings = { PromptShapes.SUBAGENT_REPORT, PromptShapes.ANOTHER_SESSIONS_MESSAGE, PromptShapes.USAGE_LIMIT_CONTINUATION })
    void stopsNoReading(String foreign) throws Exception {
        submit(HOLDER, foreign);
        submit(HOLDER, TYPED);
        stop(HOLDER, TYPED_REPLY);

        speech.awaitSpoken(1);
        assertThat(speech.stops()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = { PromptShapes.SUBAGENT_REPORT, PromptShapes.ANOTHER_SESSIONS_MESSAGE, PromptShapes.USAGE_LIMIT_CONTINUATION })
    void readsNoReplyToItAloud(String foreign) throws Exception {
        submit(HOLDER, TYPED);
        stop(HOLDER, TYPED_REPLY);
        submit(HOLDER, foreign);
        stop(HOLDER, FOREIGN_REPLY);
        submit(HOLDER, TYPED);
        stop(HOLDER, TYPED_REPLY);

        speech.awaitSpoken(2);
        assertThat(speech.spoken()).containsExactly(TYPED_REPLY, TYPED_REPLY);
    }

    @ParameterizedTest
    @ValueSource(strings = { PromptShapes.TYPED_SLASH_COMMAND, PromptShapes.TYPED_SKILL })
    void keepsASkillOrSlashCommandTheCaptainTypesATypedMessage(String typed) throws Exception {
        home.changePresence().quiet();

        submit(STANDBY, typed);
        stop(STANDBY, TYPED_REPLY);

        assertThat(home.captainMessages().sentIn(STANDBY).lastTyped()).hasValueSatisfying(message -> assertThat(message.text()).isEqualTo(typed));
        assertThat(home.presenceQuery().current().isPresent()).isTrue();
        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(STANDBY));
        speech.awaitSpoken(1);
        assertThat(speech.stops()).isEqualTo(1);
        assertThat(speech.spoken()).containsExactly(TYPED_REPLY);
    }

    private void submit(UUID session, String prompt) throws Exception {
        home.clock().advance(Duration.ofSeconds(1));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/user-prompt-submit");
        controller.hook("user-prompt-submit", new JsonMapper().readTree(payload(session, "prompt", prompt)), new Caller.Primary(session), null, null, null,
                request);
        afterTheAnswer.afterCompletion(request, new MockHttpServletResponse(), controller, null);
    }

    private void stop(UUID session, String reply) throws Exception {
        home.clock().advance(Duration.ofSeconds(1));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/stop");
        controller.hook("stop", new JsonMapper().readTree(payload(session, "last_assistant_message", reply)), new Caller.Primary(session), null, null, null,
                request);
        afterTheAnswer.afterCompletion(request, new MockHttpServletResponse(), controller, null);
    }

    private static String payload(UUID session, String field, String text) {
        return new JsonMapper().writeValueAsString(Map.of("session_id", session.toString(), field, text));
    }

    private static final class Witness implements Speech {

        private final List<String> spoken = new CopyOnWriteArrayList<>();
        private final Semaphore stopped = new Semaphore(0);
        private final Semaphore spokenOut = new Semaphore(0);

        @Override
        public void speak(SpokenReply reply, Delivery delivery) {
            spoken.add(reply.words());
            spokenOut.release();
        }

        @Override
        public void stop() {
            stopped.release();
        }

        int stops() {
            return stopped.availablePermits();
        }

        void awaitSpoken(int count) throws InterruptedException {
            assertThat(spokenOut.tryAcquire(count, Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).isTrue();
        }

        List<String> spoken() {
            return List.copyOf(spoken);
        }

        @Override
        public SpeechState state() {
            return SpeechState.off(TestHome.START);
        }

        @Override
        public SpeechState lastKnownState() {
            return SpeechState.off(TestHome.START);
        }

        @Override
        public void switched() {
        }
    }
}
