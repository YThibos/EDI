package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CaptainMessage;
import io.github.ythibos.edi.domain.authority.CaptainMessages;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.Hearing;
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
    private static final String ORDER = "Drop fit-lamp.";
    private static final String FOREIGN_REPLY = "The lamp is lit, said the foreign prompt.";
    private static final String TYPED_REPLY = "The lamp is lit.";
    private static final String TRANSCRIPT = "/claude/session.jsonl";

    @TempDir
    private Path directory;

    private TestHome home;
    private final RecordingNote spark = new RecordingNote(MessageNotePlace.SPARK, true, "A spark was caught.");
    private final RecordingNote reminder = new RecordingNote(MessageNotePlace.REMINDER, false, "The personality reminder.");
    private Witness speech;
    private AfterTheAnswer afterTheAnswer;
    private HookController controller;

    @BeforeEach
    void openAFleetWithSpeechOnAndTwoPrimarySessions() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        speech = new Witness();
        afterTheAnswer = new AfterTheAnswer();
        controller = new HookController(home.workerHooks(), home.reportReview(), home.primaryHooks(), home.guardToolCall(), new MessageNotes(List.of(spark, reminder)), null,
                home.sessionStartDigest(), PresenterFixtures.sessionStartDigestText(), home.undeliveredAnswers(), home.speakFinishedReplies(speech),
                home.showTheMessageReadOn(home.showTheVisor()), home.checkTheExchange(), afterTheAnswer, new JsonMapper());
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

    @ParameterizedTest
    @EnumSource(value = RecordedSource.class, names = { "SCHEDULED_TASK", "NOT_RECORDED" })
    void countsAPromptThatIsNotRecordedAsTypedAsNoWordOfTheCaptain(RecordedSource source) throws Exception {
        submitRecordedAs(source, HOLDER, ORDER);

        assertThat(home.captainMessages().sentIn(HOLDER).lastTyped()).isEmpty();
        assertThat(home.captainMessages().sentIn(HOLDER).typed(ORDER)).isFalse();
        assertThat(home.captainMessages().sentIn(HOLDER).messages()).singleElement().isInstanceOf(NotTypedMessage.class);
    }

    @ParameterizedTest
    @EnumSource(value = RecordedSource.class, names = { "SCHEDULED_TASK", "NOT_RECORDED" })
    void movesNoPresenceAndClaimsNoRoleForAPromptThatIsNotRecordedAsTyped(RecordedSource source) throws Exception {
        home.changePresence().quiet();

        submitRecordedAs(source, STANDBY, TYPED);

        assertThat(home.presenceQuery().current().isPresent()).isFalse();
        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(HOLDER));
    }

    @ParameterizedTest
    @EnumSource(value = RecordedSource.class, names = { "SCHEDULED_TASK", "NOT_RECORDED" })
    void stopsNoReadingAndReadsNoReplyAloudForAPromptThatIsNotRecordedAsTyped(RecordedSource source) throws Exception {
        submit(HOLDER, TYPED);
        stop(HOLDER, TYPED_REPLY);
        submitRecordedAs(source, HOLDER, TYPED);
        stop(HOLDER, FOREIGN_REPLY);
        submit(HOLDER, TYPED);
        stop(HOLDER, TYPED_REPLY);

        speech.awaitSpoken(2);
        assertThat(speech.spoken()).containsExactly(TYPED_REPLY, TYPED_REPLY);
        assertThat(speech.stops()).isEqualTo(2);
    }

    @Test
    void countsAMessageWhoseEntryWasNotWrittenWhenItsHookRanAsTypedAtTheFirstToolCallOfItsTurn() throws Exception {
        home.changePresence().quiet();
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, STANDBY, ORDER);
        assertThat(home.captainMessages().sentIn(STANDBY).lastTyped()).isEmpty();
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        beforeAToolCall(STANDBY);

        assertThat(home.captainMessages().sentIn(STANDBY).lastTyped()).hasValueSatisfying(message -> assertThat(message.text()).isEqualTo(ORDER));
        assertThat(home.presenceQuery().current().isPresent()).isTrue();
        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(STANDBY));
        speech.awaitStopped(1);
        assertThat(speech.stops()).isEqualTo(1);
    }

    @Test
    void countsAMessageWhoseEntryWasNotWrittenWhenItsHookRanAsTypedAtTheStopOfATurnThatRanNoTool() throws Exception {
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, HOLDER, ORDER);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        stop(HOLDER, TYPED_REPLY);

        assertThat(home.captainMessages().sentIn(HOLDER).lastTyped()).hasValueSatisfying(message -> assertThat(message.text()).isEqualTo(ORDER));
        speech.awaitSpoken(1);
        assertThat(speech.spoken()).containsExactly(TYPED_REPLY);
        speech.awaitStopped(1);
        assertThat(speech.stops()).isEqualTo(1);
    }

    @Test
    void givesWhatATypedMessageDrawsAtItsHookAtTheFirstToolCallOnceItSettlesAsTypedAndNotBefore() throws Exception {
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, STANDBY, ORDER);
        assertThat(spark.told()).isEmpty();
        assertThat(reminder.told()).isEmpty();
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        String answer = beforeAToolCall(STANDBY);

        assertThat(answer).contains("\"hookEventName\":\"PreToolUse\"").contains("A spark was caught.\\nThe personality reminder.");
        assertThat(spark.told()).containsExactly(ORDER);
        assertThat(reminder.told()).containsExactly(ORDER);
        assertThat(beforeAToolCall(STANDBY)).isEmpty();
        assertThat(reminder.told()).containsExactly(ORDER);
    }

    @Test
    void givesTheNotesOfAMessageThatSettlesAtTheNextPromptInTheAnswerToThatPromptBeforeThePromptsOwn() throws Exception {
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, STANDBY, ORDER);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        String answer = submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, STANDBY, "Anything else?");

        assertThat(answer).contains("A spark was caught.\\nThe personality reminder.");
        assertThat(spark.told()).containsExactly(ORDER);
        assertThat(reminder.told()).containsExactly(ORDER);
        assertThat(beforeAToolCall(STANDBY)).isEmpty();
    }

    @Test
    void settlesTheMessageAtASubagentsToolCallAndLeavesItsNotesAndTheStopOfTheReadingToThePrimarysOwnNextHook() throws Exception {
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, STANDBY, ORDER);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(beforeAToolCall(STANDBY, Map.of("agent_id", "acc21eaa38a6f4f47", "agent_type", "general-purpose"))).isEmpty();
        assertThat(home.captainMessages().sentIn(STANDBY).lastTyped()).isPresent();
        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(STANDBY));
        assertThat(spark.told()).isEmpty();

        assertThat(beforeAToolCall(STANDBY)).contains("A spark was caught.");
        assertThat(spark.told()).containsExactly(ORDER);
        speech.awaitStopped(1);
        assertThat(speech.stops()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"stop-failure", "session-end"})
    void catchesTheSparkOfAMessageWhoseTurnEndsWithoutAStop(String ending) throws Exception {
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, HOLDER, ORDER);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        hook(ending, HOLDER, Map.of());

        assertThat(home.captainMessages().sentIn(HOLDER).lastTyped()).isPresent();
        assertThat(spark.told()).containsExactly(ORDER);
        assertThat(reminder.told()).isEmpty();
    }

    @Test
    void leavesTheReadingOfAReplyThatBeganAfterTheMessageThatSettlesLate() throws Exception {
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, STANDBY, ORDER);
        submit(HOLDER, "How is the horn?");
        speech.awaitStopped(1);
        stop(HOLDER, TYPED_REPLY);
        speech.awaitSpoken(1);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        beforeAToolCall(STANDBY);
        submit(HOLDER, "And the bell?");
        speech.awaitStopped(2);

        assertThat(speech.stops()).isEqualTo(2);
    }

    @Test
    void speaksNoReplyIntoAMeetingThatBeganAfterTheMessageWhilePresenceWasAlreadyQuiet() throws Exception {
        home.writing("config/machine.yaml", "presence:\n  calendar: outlook\n");
        Instant meeting = home.clock().now().plus(Duration.ofMinutes(1));
        home.windowsSide().showingTheCalendar("[{\"Subject\":\"Sprint review\",\"Start\":\"" + meeting + "\",\"End\":\"" + meeting.plus(Duration.ofMinutes(30))
                + "\",\"AllDay\":false,\"ResponseStatus\":3,\"BusyStatus\":2}]");
        home.changePresence().quiet();
        home.followThePresence().follow();
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, HOLDER, ORDER);
        home.clock().advance(Duration.ofMinutes(2));
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        stop(HOLDER, TYPED_REPLY);

        assertThat(home.replyHearings().nextKept().hearing()).isEqualTo(Hearing.CAPTAIN_QUIET);
        assertThat(speech.spoken()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = RecordedSource.class, names = "TYPED_BY_A_PERSON", mode = EnumSource.Mode.EXCLUDE)
    void asksNoNoteAboutAPromptThatIsNotRecordedAsTypedByAPerson(RecordedSource source) throws Exception {
        assertThat(submitRecordedAs(source, HOLDER, ORDER)).isEmpty();

        assertThat(spark.told()).isEmpty();
        assertThat(reminder.told()).isEmpty();
    }

    @Test
    void givesATimersMessageNoNoteAtTheFirstToolCall() throws Exception {
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, STANDBY, ORDER);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.SCHEDULED_TASK);

        assertThat(beforeAToolCall(STANDBY)).isEmpty();

        assertThat(spark.told()).isEmpty();
        assertThat(reminder.told()).isEmpty();
    }

    @Test
    void catchesTheSparkButGivesNoNoteWhenAMessageSettlesAsTypedAtTheStopOfATurnThatRanNoTool() throws Exception {
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, HOLDER, ORDER);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.TYPED_BY_A_PERSON);

        stop(HOLDER, TYPED_REPLY);

        assertThat(spark.told()).containsExactly(ORDER);
        assertThat(reminder.told()).isEmpty();
    }

    @Test
    void keepsAMessageATimerSubmittedNotTypedAtTheFirstToolCallAndReadsNoReplyToItAloud() throws Exception {
        home.changePresence().quiet();
        submitRecordedAs(RecordedSource.NOT_YET_WRITTEN, STANDBY, ORDER);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(ORDER, RecordedSource.SCHEDULED_TASK);

        beforeAToolCall(STANDBY);
        stop(STANDBY, FOREIGN_REPLY);

        assertThat(home.captainMessages().sentIn(STANDBY).messages()).singleElement().isInstanceOf(NotTypedMessage.class);
        assertThat(home.presenceQuery().current().isPresent()).isFalse();
        assertThat(speech.stops()).isZero();
        assertThat(speech.spoken()).isEmpty();
    }

    @Test
    void keepsATimerWhoseTextEqualsAnEarlierTypedMessageApartFromIt() throws Exception {
        submit(HOLDER, ORDER);

        submitRecordedAs(RecordedSource.SCHEDULED_TASK, HOLDER, ORDER);

        CaptainMessages sent = home.captainMessages().sentIn(HOLDER);
        assertThat(sent.messages()).extracting(CaptainMessage::number).containsExactly(1, 2);
        assertThat(sent.messages().get(1)).isInstanceOf(NotTypedMessage.class);
        assertThat(sent.cite(new Citation.Verbatim(ORDER)).source().number()).isEqualTo(1);
        assertThatThrownBy(() -> sent.cite(new Citation.WholeMessage(2))).isInstanceOf(Refusal.class).hasMessageContaining("scheduled task");
    }

    @Test
    void refusesToCiteATimersWordsAndSaysWhereTheyCameFrom() throws Exception {
        submitRecordedAs(RecordedSource.SCHEDULED_TASK, HOLDER, ORDER);

        CaptainMessages sent = home.captainMessages().sentIn(HOLDER);

        assertThatThrownBy(() -> sent.cite(new Citation.Verbatim(ORDER))).isInstanceOf(Refusal.class)
                .hasMessageContaining("Message 1 came from a scheduled task, a timer, and not from the captain");
        assertThatThrownBy(() -> sent.cite(new Citation.OneLine(1, 1))).isInstanceOf(Refusal.class).hasMessageContaining("scheduled task");
    }

    @Test
    void refusesToCiteAPromptWhoseSourceTheCoreCouldNotTellAndSaysSo() throws Exception {
        submitRecordedAs(RecordedSource.NOT_RECORDED, HOLDER, ORDER);

        CaptainMessages sent = home.captainMessages().sentIn(HOLDER);

        assertThatThrownBy(() -> sent.cite(new Citation.WholeMessage(1))).isInstanceOf(Refusal.class)
                .hasMessageContaining("arrived from a source the core could not tell")
                .hasMessageContaining("the captain gives it again by typing it");
        assertThatThrownBy(() -> sent.cite(new Citation.Verbatim(ORDER))).isInstanceOf(Refusal.class).hasMessageContaining("could not tell");
    }

    @Test
    void keepsAMessageTheCaptainTypesWhileATimerIsDueATypedMessage() throws Exception {
        submitRecordedAs(RecordedSource.SCHEDULED_TASK, HOLDER, "Check the build.");
        submit(HOLDER, ORDER);

        CaptainMessages sent = home.captainMessages().sentIn(HOLDER);

        assertThat(sent.lastTyped()).hasValueSatisfying(message -> assertThat(message.text()).isEqualTo(ORDER));
        assertThat(sent.cite(new Citation.Verbatim(ORDER)).source().number()).isEqualTo(2);
    }

    private String submitRecordedAs(RecordedSource source, UUID session, String prompt) throws Exception {
        home.runtime().transcriptRecordsTheNextPromptAs(source);
        return submit(session, prompt);
    }

    private String submit(UUID session, String prompt) throws Exception {
        home.clock().advance(Duration.ofSeconds(1));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/user-prompt-submit");
        String answer = Objects.requireNonNullElse(controller.hook("user-prompt-submit", new JsonMapper().readTree(payload(session, "prompt", prompt)),
                new Caller.Primary(session), null, null, null, request).getBody(), "");
        afterTheAnswer.afterCompletion(request, new MockHttpServletResponse(), controller, null);
        return answer;
    }

    private void stop(UUID session, String reply) throws Exception {
        home.clock().advance(Duration.ofSeconds(1));
        home.listenForWakesIn(session);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/stop");
        controller.hook("stop", new JsonMapper().readTree(payload(session, "last_assistant_message", reply)), new Caller.Primary(session), null, null, null,
                request);
        afterTheAnswer.afterCompletion(request, new MockHttpServletResponse(), controller, null);
    }

    private String beforeAToolCall(UUID session) throws Exception {
        return beforeAToolCall(session, Map.of());
    }

    private String beforeAToolCall(UUID session, Map<String, String> more) throws Exception {
        Map<String, Object> fields = new HashMap<>(more);
        fields.putAll(Map.of("tool_name", "Read", "tool_input", Map.of("file_path", "/etc/hostname")));
        return hook("pre-tool-use", session, fields);
    }

    private String hook(String event, UUID session, Map<String, Object> more) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/" + event);
        Map<String, Object> fields = new HashMap<>(more);
        fields.putAll(Map.of("session_id", session.toString(), "transcript_path", TRANSCRIPT));
        String answer = Objects.requireNonNullElse(controller.hook(event, new JsonMapper().valueToTree(fields), new Caller.Primary(session), null, null, null,
                request).getBody(), "");
        afterTheAnswer.afterCompletion(request, new MockHttpServletResponse(), controller, null);
        return answer;
    }

    private static String payload(UUID session, String field, String text) {
        return new JsonMapper().writeValueAsString(Map.of("session_id", session.toString(), "transcript_path", TRANSCRIPT, field, text));
    }

    private static final class RecordingNote implements MessageNote {

        private final int place;
        private final boolean acts;
        private final String line;
        private final List<String> told = new CopyOnWriteArrayList<>();

        RecordingNote(int place, boolean acts, String line) {
            this.place = place;
            this.acts = acts;
            this.line = line;
        }

        @Override
        public int place() {
            return place;
        }

        @Override
        public boolean actsOnTheMessage() {
            return acts;
        }

        @Override
        public Optional<String> lineFor(UUID session, String message) {
            told.add(message);
            return Optional.of(line);
        }

        List<String> told() {
            return List.copyOf(told);
        }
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

        void awaitStopped(int count) throws InterruptedException {
            assertThat(stopped.tryAcquire(count, Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).isTrue();
            stopped.release(count);
        }

        void awaitSpoken(int count) throws InterruptedException {
            assertThat(spokenOut.tryAcquire(count, Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).isTrue();
        }

        List<String> spoken() {
            return List.copyOf(spoken);
        }

        @Override
        public boolean isReading() {
            return false;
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
