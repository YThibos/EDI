package io.github.ythibos.edi.domain.update;

import java.util.Objects;

import io.github.ythibos.edi.domain.task.TaskId;

public record ChangeNotInstalled(TaskId task, String title) {

    public ChangeNotInstalled {
        Objects.requireNonNull(task, "A change the installed build lacks is the merged work of a task.");
        Objects.requireNonNull(title, () -> "The change of " + task + " has a title.");
    }
}
