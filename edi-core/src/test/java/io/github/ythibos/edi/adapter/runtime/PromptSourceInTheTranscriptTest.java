package io.github.ythibos.edi.adapter.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import tools.jackson.databind.json.JsonMapper;

class PromptSourceInTheTranscriptTest {

    private static final PromptId PROMPT = new PromptId("5d1c0a7e");
    private static final Instant SENT = Instant.parse("2026-12-31T09:50:00Z");
    private static final String WORDS = "Check the lamp again.";
    private static final String TYPED = "\"promptSource\":\"typed\",\"turnOrigin\":\"human\",\"origin\":{\"kind\":\"human\"}";
    private static final String SCHEDULED = "\"isMeta\":true,\"promptSource\":\"system\",\"turnOrigin\":\"scheduled\",\"scheduledTaskId\":\"39d89660\"";

    @TempDir
    private Path directory;

    private final ClaudeTranscript transcripts = new ClaudeTranscript(new JsonMapper());

    static Stream<Arguments> promptsAPersonTyped() {
        return Stream.of(
                Arguments.of("2.1.270, typed, no turn origin", "\"promptSource\":\"typed\",\"origin\":{\"kind\":\"human\"},\"version\":\"2.1.270\""),
                Arguments.of("2.1.296 to 2.1.358, typed by a human", "\"promptSource\":\"typed\",\"turnOrigin\":\"human\",\"origin\":{\"kind\":\"human\"},\"version\":\"2.1.358\""),
                Arguments.of("2.1.308, typed and queued behind a turn", "\"promptSource\":\"queued\",\"turnOrigin\":\"human\",\"origin\":{\"kind\":\"human\"},\"version\":\"2.1.308\""),
                Arguments.of("2.1.303, a slash command, no prompt source", "\"turnOrigin\":\"human\",\"origin\":{\"kind\":\"human\"},\"version\":\"2.1.303\""));
    }

    static Stream<Arguments> promptsATimerSubmitted() {
        return Stream.of(
                Arguments.of("2.1.306, a one-off or recurring timer", "\"isMeta\":true,\"promptSource\":\"system\",\"turnOrigin\":\"scheduled\",\"scheduledTaskId\":\"39d89660\",\"version\":\"2.1.306\""),
                Arguments.of("2.1.310, a loop wake-up", "\"isMeta\":true,\"promptSource\":\"system\",\"wakeupSource\":\"loop_wakeup\",\"turnOrigin\":\"scheduled\",\"scheduledTaskId\":\"39d89660\",\"version\":\"2.1.310\""),
                Arguments.of("2.1.358, a dynamic wake-up", "\"isMeta\":true,\"promptSource\":\"system\",\"wakeupSource\":\"schedule_wakeup\",\"turnOrigin\":\"scheduled\",\"version\":\"2.1.358\""),
                Arguments.of("a timer entry that names only its task", "\"promptSource\":\"system\",\"scheduledTaskId\":\"39d89660\",\"version\":\"2.1.400\""));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("promptsAPersonTyped")
    void readsAPromptAPersonTypedAsTyped(String release, String origin) throws IOException {
        Path transcript = recording(entry("p1", WORDS, origin));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).as(release).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("promptsATimerSubmitted")
    void readsAPromptATimerSubmittedAsScheduled(String release, String origin) throws IOException {
        Path transcript = recording(entry("p1", WORDS, origin));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).as(release).isEqualTo(RecordedSource.SCHEDULED_TASK);
    }

    @Test
    void readsAPromptThatClaudeCodeReceivedFromItsCallerAsAnotherSource() throws IOException {
        Path transcript = recording(entry("p1", WORDS, "\"promptSource\":\"sdk\",\"turnOrigin\":\"sdk\",\"version\":\"2.1.358\""));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.ANOTHER_SOURCE);
    }

    @Test
    void readsAPromptThatNamesNoOriginAsNotRecorded() throws IOException {
        Path transcript = recording(entry("p1", WORDS, "\"version\":\"2.1.316\""));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.NOT_RECORDED);
    }

    @Test
    void readsAPromptThatIsNotInTheTranscriptNorATranscriptThatIsNotThereAsNotYetWritten() throws IOException {
        Path transcript = recording(entry("p1", WORDS, TYPED));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p2"), "Something else.")).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
        assertThat(transcripts.sourceRecorded(directory.resolve("absent.jsonl"), new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
        assertThat(transcripts.sourceRecorded(recording("not json at all"), new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    @Test
    void readsThePromptOfAHookThatRunsBeforeClaudeCodeWritesItsEntryAsNotYetWrittenAndThenAsTyped() throws IOException {
        String earlierTurn = String.join("\n", entry("p0", "Fit the lamp.", TYPED), assistantToolUse("t1"), toolResult("p0", "t1"), assistantText());
        Path transcript = recording(earlierTurn);

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.NOT_YET_WRITTEN);

        Files.writeString(transcript, entry("p1", WORDS, TYPED) + "\n" + hookAttachment() + "\n", StandardOpenOption.APPEND);

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
    }

    @Test
    void readsATypedPromptAsTypedWhateverToolResultsAndAttachmentsFollowItUnderTheSamePromptId() throws IOException {
        Path transcript = recording(entry("p1", WORDS, TYPED), hookAttachment(), assistantToolUse("t1"), toolResult("p1", "t1"), assistantToolUse("t2"),
                toolResult("p1", "t2"), entry("p1", "Stop hook feedback: carry on.", "\"isMeta\":true"), assistantText());

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
        assertThat(transcripts.sourceRecorded(transcript, PromptId.UNNAMED, WORDS)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
    }

    @Test
    void readsATimersPromptAsScheduledWhateverToolResultsFollowIt() throws IOException {
        Path transcript = recording(entry("p1", WORDS, SCHEDULED), assistantToolUse("t1"), toolResult("p1", "t1"), assistantText());

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.SCHEDULED_TASK);
    }

    @Test
    void tellsTheMessageTheCaptainTypedWhileATimerFiredFromTheTimerByItsWordsWhenBothShareThePromptId() throws IOException {
        Path transcript = recording(entry("p1", "Check the build.", SCHEDULED), entry("p1", "Fit the lamp.", TYPED));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), "Fit the lamp.")).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), "Check the build.")).isEqualTo(RecordedSource.SCHEDULED_TASK);
    }

    @Test
    void takesTheMoreDoubtfulSourceWhenTwoEntriesOfThePromptSayTheSameWords() throws IOException {
        Path transcript = recording(entry("p1", WORDS, TYPED), entry("p1", WORDS, SCHEDULED));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.SCHEDULED_TASK);
    }

    @Test
    void readsATimerWhoseTextEqualsAnEarlierTypedMessageByItsOwnPromptId() throws IOException {
        Path transcript = recording(entry("p1", WORDS, TYPED), entry("p2", WORDS, SCHEDULED));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p2"), WORDS)).isEqualTo(RecordedSource.SCHEDULED_TASK);
    }

    @Test
    void readsTheLatestEntrySayingTheSameWordsWhenThePayloadNamesNoPromptId() throws IOException {
        Path transcript = recording(entry("p1", WORDS, TYPED), entry("p2", WORDS, SCHEDULED));

        assertThat(transcripts.sourceRecorded(transcript, PromptId.UNNAMED, WORDS)).isEqualTo(RecordedSource.SCHEDULED_TASK);
        assertThat(transcripts.sourceRecorded(transcript, PromptId.UNNAMED, "Never said.")).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    @Test
    void readsATypedPromptWhoseTextIsAListOfTextBlocks() throws IOException {
        String blocks = "{\"type\":\"user\",\"promptId\":\"p1\"," + TYPED + ",\"message\":{\"role\":\"user\",\"content\":[{\"type\":\"text\",\"text\":\"" + WORDS + "\"}]}}";

        assertThat(transcripts.sourceRecorded(recording(blocks), new PromptId("p1"), WORDS)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
    }

    @Test
    void ignoresTheResultOfAToolThatSharesThePromptId() throws IOException {
        String toolResult = "{\"type\":\"user\",\"promptId\":\"p1\",\"message\":{\"role\":\"user\",\"content\":[{\"type\":\"tool_result\",\"content\":\"ok\"}]}}";

        assertThat(transcripts.sourceRecorded(recording(entry("p1", WORDS, TYPED), toolResult), new PromptId("p1"), WORDS))
                .isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
    }

    @Test
    void readsAPromptWhoseWordsNoEntryOfItsIdHoldsAsNotYetWrittenWhateverElseTheTurnHolds() throws IOException {
        Path transcript = recording(entry("p1", "Fit the lamp.", TYPED), entry("p1", "Stop hook feedback: carry on.", "\"isMeta\":true"));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), "Check the build.")).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    @Test
    void readsASlashCommandTheCaptainTypedByTheCommandItsEntryHolds() throws IOException {
        String command = "<command-message>speech</command-message>\\n<command-name>/speech</command-name>\\n<command-args>on</command-args>";
        Path transcript = recording(entry("p1", command, "\"turnOrigin\":\"human\",\"origin\":{\"kind\":\"human\"}"));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), "/speech on")).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), "/speech off")).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    @Test
    void findsAPromptWhoseEntryIsLongerThanTheTailOfTheTranscript() throws IOException {
        String pasted = "x".repeat(600 * 1024);
        Path transcript = recording(entry("p1", WORDS + " " + pasted, TYPED), entry("p2", "Another prompt.", TYPED), entry("p3", "And another.", TYPED));

        assertThat(transcripts.sourceRecorded(transcript, new PromptId("p1"), WORDS + " " + pasted)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
    }

    @Test
    void readsTheSourceOfAMessageByItsPromptIdWhateverOtherPromptsSayTheSameWordsInTheSameMinute() throws IOException {
        Path transcript = recording(timed("2026-12-31T09:50:00.200Z", entry("p1", WORDS, TYPED)), timed("2026-12-31T09:50:20.000Z", entry("p2", WORDS, SCHEDULED)));

        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, new PromptId("p1"), WORDS, SENT)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, new PromptId("p2"), WORDS, SENT)).isEqualTo(RecordedSource.SCHEDULED_TASK);
        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, new PromptId("p3"), WORDS, SENT)).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    @Test
    void readsTheSourceOfAMessageByItsWordsAndTheMomentItWasSentWhenTheHookNamedNoPromptId() throws IOException {
        Path transcript = recording(
                timed("2026-12-31T08:00:00.000Z", entry("p0", WORDS, TYPED)),
                timed("2026-12-31T09:50:00.200Z", entry("p1", "Fit the lamp.", TYPED)),
                timed("2026-12-31T09:49:59.800Z", entry("p2", "Check the build.", SCHEDULED)));

        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, PromptId.UNNAMED, "Fit the lamp.", SENT)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, PromptId.UNNAMED, "Check the build.", SENT)).isEqualTo(RecordedSource.SCHEDULED_TASK);
        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, PromptId.UNNAMED, WORDS, SENT)).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    @Test
    void takesTheMoreDoubtfulSourceWhenTwoEntriesOfTheSamePromptIdSayTheSameWords() throws IOException {
        Path transcript = recording(timed("2026-12-31T09:50:00.100Z", entry("p1", WORDS, TYPED)), timed("2026-12-31T09:50:01.100Z", entry("p1", WORDS, SCHEDULED)));

        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, new PromptId("p1"), WORDS, SENT)).isEqualTo(RecordedSource.SCHEDULED_TASK);
    }

    @Test
    void readsAnEntryNamingNoOriginAsNotRecordedAndAMissingTranscriptOrEntryAsNotYetWritten() throws IOException {
        Path noOrigin = recording(timed("2026-12-31T09:50:00.100Z", entry("p1", WORDS, "\"version\":\"2.1.358\"")));

        assertThat(transcripts.sourceRecordedOfTheMessage(noOrigin, new PromptId("p1"), WORDS, SENT)).isEqualTo(RecordedSource.NOT_RECORDED);
        assertThat(transcripts.sourceRecordedOfTheMessage(directory.resolve("absent.jsonl"), new PromptId("p1"), WORDS, SENT)).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
        assertThat(transcripts.sourceRecordedOfTheMessage(recording("not json at all"), new PromptId("p1"), WORDS, SENT)).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    static Stream<Arguments> messagesTakenIntoARunningTurn() {
        return Stream.of(
                Arguments.of("2.1.260 to 2.1.358, a message the captain typed", "\"humanTurn\":true,\"origin\":{\"kind\":\"human\"}", RecordedSource.TYPED_BY_A_PERSON),
                Arguments.of("2.1.260, before the turn of a person was marked", "\"origin\":{\"kind\":\"human\"}", RecordedSource.TYPED_BY_A_PERSON),
                Arguments.of("2.1.358, a person's turn that names no origin", "\"humanTurn\":true", RecordedSource.TYPED_BY_A_PERSON),
                Arguments.of("2.1.358, sent by the caller of a headless run", "\"rowSource\":\"local\",\"hostsOwnTurn\":true", RecordedSource.NOT_RECORDED),
                Arguments.of("a scheduled task's", "\"scheduledTaskId\":\"39d89660\"", RecordedSource.SCHEDULED_TASK),
                Arguments.of("another session's", "\"humanTurn\":true,\"origin\":{\"kind\":\"peer\"}", RecordedSource.ANOTHER_SOURCE));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("messagesTakenIntoARunningTurn")
    void readsAMessageTakenIntoARunningTurnByTheAttachmentThatHoldsItInThatTurn(String release, String origin, RecordedSource expected) throws IOException {
        Path transcript = recording(entry("p0", "Paint the wall.", TYPED), assistantText(), entry("p1", "Check the build.", SCHEDULED), assistantToolUse("t1"),
                toolResult("p1", "t1"), taken(WORDS, origin), assistantText(), entry("p2", "Fit the horn.", TYPED));

        assertThat(sourceOfTheMessage(transcript, "p1")).as(release).isEqualTo(expected);
        assertThat(sourceOfTheMessage(transcript, "p0")).as(release).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
        assertThat(sourceOfTheMessage(transcript, "p2")).as(release).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    @Test
    void readsAMessageTakenIntoARunningTurnByTheWordsTypedWhenClaudeCodeWroteThemOutFurther() throws IOException {
        Path transcript = recording(entry("p1", "Check the build.", SCHEDULED), taken(WORDS + " And what the paste held.", "\"humanTurn\":true,\"typed\":\"" + WORDS + "\""));

        assertThat(sourceOfTheMessage(transcript, "p1")).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
    }

    @Test
    void readsAMessageTakenIntoARunningTurnByItsWordsAndMomentWhenTheHookNamedNoPromptId() throws IOException {
        Path transcript = recording(timed("2026-12-31T09:50:00.100Z", taken(WORDS, "\"humanTurn\":true")));

        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, PromptId.UNNAMED, WORDS, SENT)).isEqualTo(RecordedSource.TYPED_BY_A_PERSON);
        assertThat(transcripts.sourceRecordedOfTheMessage(transcript, PromptId.UNNAMED, WORDS, SENT.plusSeconds(120))).isEqualTo(RecordedSource.NOT_YET_WRITTEN);
    }

    @Test
    void refusesToReadASourceFromATranscriptItCannotRead() {
        assertThatThrownBy(() -> transcripts.sourceRecordedOfTheMessage(directory, new PromptId("p1"), WORDS, SENT)).isInstanceOf(ProgramFailure.class)
                .hasMessageContaining("cannot be read");
    }

    @Test
    void listsEveryDistinctPromptATimerSubmittedAndNoOtherPrompt() throws IOException {
        Path transcript = recording(entry("p1", "Fit the lamp.", TYPED), entry("p2", "Check the build.", SCHEDULED), entry("p3", "Check the build.", SCHEDULED),
                entry("p4", "Drop fit-lamp.", SCHEDULED));

        assertThat(transcripts.scheduledPrompts(transcript)).hasValue(List.of("Check the build.", "Drop fit-lamp."));
        assertThat(transcripts.scheduledPrompts(directory.resolve("absent.jsonl"))).isEmpty();
    }

    private RecordedSource sourceOfTheMessage(Path transcript, String promptId) {
        return transcripts.sourceRecordedOfTheMessage(transcript, new PromptId(promptId), WORDS, SENT);
    }

    private static String taken(String text, String origin) {
        return "{\"type\":\"attachment\",\"attachment\":{\"type\":\"queued_command\",\"prompt\":\"" + text + "\",\"commandMode\":\"prompt\"," + origin + "}}";
    }

    private static String timed(String timestamp, String entry) {
        return entry.replaceFirst("^\\{", "{\"timestamp\":\"" + timestamp + "\",");
    }

    private static String assistantToolUse(String toolUse) {
        return "{\"type\":\"assistant\",\"message\":{\"role\":\"assistant\",\"content\":[{\"type\":\"tool_use\",\"id\":\"" + toolUse + "\",\"name\":\"Bash\",\"input\":{}}]}}";
    }

    private static String assistantText() {
        return "{\"type\":\"assistant\",\"message\":{\"role\":\"assistant\",\"content\":[{\"type\":\"text\",\"text\":\"Done.\"}]}}";
    }

    private static String toolResult(String promptId, String toolUse) {
        return "{\"type\":\"user\",\"promptId\":\"" + promptId + "\",\"sourceToolAssistantUUID\":\"a1\",\"toolUseResult\":{\"stdout\":\"ok\"},"
                + "\"message\":{\"role\":\"user\",\"content\":[{\"type\":\"tool_result\",\"tool_use_id\":\"" + toolUse + "\",\"content\":\"ok\"}]}}";
    }

    private static String hookAttachment() {
        return "{\"type\":\"attachment\",\"attachment\":{\"type\":\"hook_additional_context\",\"hookEvent\":\"UserPromptSubmit\",\"content\":[\"Note.\"]}}";
    }

    private static String entry(String promptId, String text, String origin) {
        return "{\"type\":\"user\",\"promptId\":\"" + promptId + "\"," + origin + ",\"message\":{\"role\":\"user\",\"content\":\"" + text + "\"}}";
    }

    private Path recording(String... lines) throws IOException {
        return Files.writeString(directory.resolve("session.jsonl"), String.join("\n", lines) + "\n");
    }
}
