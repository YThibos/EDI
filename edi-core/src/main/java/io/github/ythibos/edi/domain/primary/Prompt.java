package io.github.ythibos.edi.domain.primary;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.OperationalText;

public record Prompt(String text, RecordedSource recorded) {

    private static final String NOTIFICATION = "<task-notification>";
    private static final String WAKE_LINE = "<event>EDI wake: ";
    private static final String MONITOR_SUMMARY = "<summary>Monitor";
    private static final String AGENT_MESSAGE = "<agent-message from=";
    private static final String USAGE_LIMIT_CONTINUATION = "Your claude.ai usage limit has reset. Continue the task you were working on when the limit was reached";
    private static final Pattern NUMBERED_WAKE = Pattern.compile("^(\\d{1,18})\\. ", Pattern.MULTILINE);

    public Prompt {
        text = Objects.requireNonNullElse(text, "");
        Objects.requireNonNull(recorded, "A prompt says what Claude Code recorded about where it came from.");
    }

    public static boolean isShapedLikeATypedMessage(String text) {
        return originByShape(text.strip()).isEmpty();
    }

    public boolean isTypedByTheCaptain() {
        return !text.isBlank() && origin() == PromptOrigin.CAPTAIN;
    }

    public boolean awaitsItsSource() {
        return recorded == RecordedSource.NOT_YET_WRITTEN && origin() == PromptOrigin.UNKNOWN_SOURCE;
    }

    public boolean mayBeTheCaptains() {
        return isTypedByTheCaptain() || awaitsItsSource();
    }

    public PromptOrigin origin() {
        return originByShape(text.strip()).orElseGet(this::originRecorded);
    }

    public TurnKind turnKind() {
        return text.isBlank() ? TurnKind.UPKEEP : origin().turnKind();
    }

    public List<Long> wakesNamed() {
        return origin() == PromptOrigin.WAKE_STREAM ? risingNumbersOf(NUMBERED_WAKE.matcher(text)) : List.of();
    }

    private PromptOrigin originRecorded() {
        return switch (recorded) {
            case TYPED_BY_A_PERSON -> PromptOrigin.CAPTAIN;
            case SCHEDULED_TASK -> PromptOrigin.SCHEDULED_TASK;
            case ANOTHER_SOURCE -> PromptOrigin.ANOTHER_SOURCE;
            case NOT_RECORDED, NOT_YET_WRITTEN -> PromptOrigin.UNKNOWN_SOURCE;
        };
    }

    private static Optional<PromptOrigin> originByShape(String opening) {
        if (opening.startsWith(NOTIFICATION)) {
            return Optional.of(originOfTheNotification(opening));
        }
        if (opening.startsWith(AGENT_MESSAGE)) {
            return Optional.of(PromptOrigin.ANOTHER_AGENT_OR_SESSION);
        }
        if (opening.startsWith(USAGE_LIMIT_CONTINUATION)) {
            return Optional.of(PromptOrigin.CLAUDE_CODES_CONTINUATION);
        }
        return OperationalText.isMarked(opening) ? Optional.of(PromptOrigin.CORES_OPERATIONAL_TEXT) : Optional.empty();
    }

    private static PromptOrigin originOfTheNotification(String notification) {
        if (notification.contains(WAKE_LINE)) {
            return PromptOrigin.WAKE_STREAM;
        }
        return notification.contains(MONITOR_SUMMARY) ? PromptOrigin.MONITOR_EVENT : PromptOrigin.PRIMARYS_OWN_BACKGROUND_WORK;
    }

    private static List<Long> risingNumbersOf(Matcher numberedLine) {
        List<Long> rising = new ArrayList<>();
        while (numberedLine.find()) {
            long number = Long.parseLong(numberedLine.group(1));
            if (rising.isEmpty() || number > rising.getLast()) {
                rising.add(number);
            }
        }
        return List.copyOf(rising);
    }
}
