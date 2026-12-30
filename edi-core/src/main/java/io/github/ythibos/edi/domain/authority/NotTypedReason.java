package io.github.ythibos.edi.domain.authority;

import java.util.Arrays;

public enum NotTypedReason {
    SCHEDULED_TASK("scheduled", "came from a scheduled task, a timer, and not from the captain", "arrived from a scheduled task"),
    UNKNOWN_SOURCE("unplaced", "arrived from a source the core could not tell, because Claude Code's transcript did not say where it came from",
            "arrived from a source the core could not tell");

    private final String stored;
    private final String reason;
    private final String listed;

    NotTypedReason(String stored, String reason, String listed) {
        this.stored = stored;
        this.reason = reason;
        this.listed = listed;
    }

    public static NotTypedReason stored(String stored) {
        return Arrays.stream(values()).filter(reason -> reason.stored.equals(stored)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A prompt that is not the captain's is stored as scheduled or unplaced, not " + stored + "."));
    }

    public String stored() {
        return stored;
    }

    public String listed() {
        return listed;
    }

    String refusal(int number) {
        return "Message " + number + " " + reason + ", so it is never the captain's word; only a message the captain typed is, so the captain gives it again by typing it.";
    }
}
