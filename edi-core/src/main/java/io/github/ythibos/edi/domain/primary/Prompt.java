package io.github.ythibos.edi.domain.primary;

import java.util.Objects;

import io.github.ythibos.edi.domain.OperationalText;

public record Prompt(String text) {

    private static final String NOTIFICATION = "<task-notification>";
    private static final String WAKE_LINE = "<event>EDI wake: ";
    private static final String MONITOR_SUMMARY = "<summary>Monitor";
    private static final String AGENT_MESSAGE = "<agent-message from=";
    private static final String USAGE_LIMIT_CONTINUATION = "Your claude.ai usage limit has reset. Continue the task you were working on when the limit was reached";

    public Prompt {
        text = Objects.requireNonNullElse(text, "");
    }

    public boolean isTypedByTheCaptain() {
        return !text.isBlank() && origin() == PromptOrigin.CAPTAIN;
    }

    public PromptOrigin origin() {
        String opening = text.strip();
        if (opening.startsWith(NOTIFICATION)) {
            return originOfTheNotification(opening);
        }
        if (opening.startsWith(AGENT_MESSAGE)) {
            return PromptOrigin.ANOTHER_AGENT_OR_SESSION;
        }
        if (opening.startsWith(USAGE_LIMIT_CONTINUATION)) {
            return PromptOrigin.CLAUDE_CODES_CONTINUATION;
        }
        if (OperationalText.isMarked(opening)) {
            return PromptOrigin.CORES_OPERATIONAL_TEXT;
        }
        return PromptOrigin.CAPTAIN;
    }

    private static PromptOrigin originOfTheNotification(String notification) {
        if (notification.contains(WAKE_LINE)) {
            return PromptOrigin.WAKE_STREAM;
        }
        return notification.contains(MONITOR_SUMMARY) ? PromptOrigin.MONITOR_EVENT : PromptOrigin.PRIMARYS_OWN_BACKGROUND_WORK;
    }
}
