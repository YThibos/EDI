package io.github.ythibos.edi.domain.primary;

public enum PromptOrigin {
    CAPTAIN,
    SCHEDULED_TASK,
    WAKE_STREAM,
    MONITOR_EVENT,
    PRIMARYS_OWN_BACKGROUND_WORK,
    ANOTHER_AGENT_OR_SESSION,
    CLAUDE_CODES_CONTINUATION,
    CORES_OPERATIONAL_TEXT,
    ANOTHER_SOURCE,
    UNKNOWN_SOURCE;

    public TurnKind turnKind() {
        return switch (this) {
            case CAPTAIN -> TurnKind.TYPED;
            case SCHEDULED_TASK, PRIMARYS_OWN_BACKGROUND_WORK, ANOTHER_AGENT_OR_SESSION, CLAUDE_CODES_CONTINUATION -> TurnKind.FOLLOW_UP;
            case WAKE_STREAM, MONITOR_EVENT, CORES_OPERATIONAL_TEXT, ANOTHER_SOURCE, UNKNOWN_SOURCE -> TurnKind.UPKEEP;
        };
    }
}
