package io.github.ythibos.edi.domain.update;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.task.TaskId;

public record UpdateWorth(List<ChangeNotInstalled> changes) {

    private static final UpdateWorth NOTHING = new UpdateWorth(List.of());

    public UpdateWorth {
        changes = List.copyOf(changes);
    }

    public static UpdateWorth nothing() {
        return NOTHING;
    }

    public boolean isWorthIt() {
        return !changes.isEmpty();
    }

    public int count() {
        return changes.size();
    }

    public boolean lacks(TaskId task) {
        return tasks().contains(task);
    }

    public List<String> titles() {
        return changes.stream().map(ChangeNotInstalled::title).toList();
    }

    private Set<TaskId> tasks() {
        return changes.stream().map(ChangeNotInstalled::task).collect(Collectors.toSet());
    }
}
