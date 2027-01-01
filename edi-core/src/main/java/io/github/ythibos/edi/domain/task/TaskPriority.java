package io.github.ythibos.edi.domain.task;

import java.util.Arrays;
import java.util.Collection;

public enum TaskPriority {
    URGENT("priority-1-urgent"),
    HIGH("priority-2-high"),
    NORMAL("priority-3-normal"),
    LOW("priority-4-low"),
    SOMEDAY("priority-5-someday");

    private final String label;

    TaskPriority(String label) {
        this.label = label;
    }

    public static TaskPriority labelledBy(Collection<String> labels) {
        return Arrays.stream(values()).filter(priority -> labels.contains(priority.label)).findFirst().orElse(NORMAL);
    }
}
