package io.github.ythibos.edi.adapter.runtime;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import tools.jackson.databind.JsonNode;

record TranscriptPrompt(PromptId namedBy, List<String> wordings, RecordedSource source) {

    private static final String USER_RECORD = "\"type\":\"user\"";
    private static final String QUEUED_MESSAGE = "queued_command";
    private static final String SCHEDULED_ORIGIN = "scheduled";
    private static final Set<String> TYPED_SOURCES = Set.of("typed", "queued");
    private static final String HUMAN = "human";
    private static final Pattern COMMAND_NAME = Pattern.compile("<command-name>\\s*([^<\\s]+)\\s*</command-name>");
    private static final Pattern COMMAND_ARGUMENTS = Pattern.compile("<command-args>(.*?)</command-args>", Pattern.DOTALL);

    static boolean mayBeHeldBy(String line) {
        return line.contains(USER_RECORD) || line.contains(QUEUED_MESSAGE);
    }

    static Optional<TranscriptPrompt> in(JsonNode record) {
        return switch (record.path("type").asString("")) {
            case "user" -> ofAnEntryOfItsOwn(record);
            case "attachment" -> ofAMessageTakenIntoTheRunningTurn(record.path("attachment"));
            default -> Optional.empty();
        };
    }

    boolean says(String text) {
        return wordings.contains(text.strip());
    }

    boolean belongsToTheTurnOf(PromptId turn) {
        return !namedBy.namesAnotherTurnThan(turn);
    }

    boolean isScheduled() {
        return source == RecordedSource.SCHEDULED_TASK;
    }

    String text() {
        return wordings.getFirst();
    }

    private static Optional<TranscriptPrompt> ofAnEntryOfItsOwn(JsonNode entry) {
        String text = ClaudeTranscript.textOf(entry.path("message").path("content")).strip();
        if (text.isEmpty() || isALineOfClaudeCodesOwn(entry)) {
            return Optional.empty();
        }
        return Optional.of(new TranscriptPrompt(new PromptId(entry.path("promptId").asString("")), wordingsOf(text, slashCommandIn(text)), sourceNamedBy(entry)));
    }

    private static Optional<TranscriptPrompt> ofAMessageTakenIntoTheRunningTurn(JsonNode attachment) {
        String text = ClaudeTranscript.textOf(attachment.path("prompt")).strip();
        if (text.isEmpty() || !attachment.path("type").asString("").equals(QUEUED_MESSAGE)) {
            return Optional.empty();
        }
        return Optional.of(new TranscriptPrompt(PromptId.UNNAMED, wordingsOf(text, attachment.path("typed").asString("").strip()), sourceNamedBy(attachment)));
    }

    private static boolean isALineOfClaudeCodesOwn(JsonNode entry) {
        return entry.path("isMeta").asBoolean(false) && sourceNamedBy(entry) == RecordedSource.NOT_RECORDED;
    }

    private static List<String> wordingsOf(String text, String otherWording) {
        return Stream.of(text, otherWording).filter(wording -> !wording.isEmpty()).distinct().toList();
    }

    private static String slashCommandIn(String text) {
        Matcher name = COMMAND_NAME.matcher(text);
        if (!name.find()) {
            return "";
        }
        Matcher arguments = COMMAND_ARGUMENTS.matcher(text);
        String command = name.group(1).startsWith("/") ? name.group(1) : "/" + name.group(1);
        return arguments.find() && !arguments.group(1).isBlank() ? command + " " + arguments.group(1).strip() : command;
    }

    private static RecordedSource sourceNamedBy(JsonNode record) {
        if (namesAScheduledTask(record)) {
            return RecordedSource.SCHEDULED_TASK;
        }
        if (namesAPerson(record)) {
            return RecordedSource.TYPED_BY_A_PERSON;
        }
        return namesAnOrigin(record) ? RecordedSource.ANOTHER_SOURCE : RecordedSource.NOT_RECORDED;
    }

    private static boolean namesAScheduledTask(JsonNode record) {
        return record.path("turnOrigin").asString("").equals(SCHEDULED_ORIGIN) || record.hasNonNull("scheduledTaskId") || record.hasNonNull("wakeupSource");
    }

    private static boolean namesAPerson(JsonNode record) {
        String source = record.path("promptSource").asString("");
        return TYPED_SOURCES.contains(source) || source.isEmpty() && (originOf(record).equals(HUMAN) || isAPersonsTurnOfNoOtherOrigin(record));
    }

    private static boolean isAPersonsTurnOfNoOtherOrigin(JsonNode record) {
        return record.path("humanTurn").asBoolean(false) && !namesAnOrigin(record);
    }

    private static boolean namesAnOrigin(JsonNode record) {
        return !record.path("promptSource").asString("").isEmpty() || !record.path("turnOrigin").asString("").isEmpty() || !originOf(record).isEmpty();
    }

    private static String originOf(JsonNode record) {
        return record.path("origin").path("kind").asString("");
    }
}
