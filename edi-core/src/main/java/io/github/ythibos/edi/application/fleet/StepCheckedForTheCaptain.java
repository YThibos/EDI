package io.github.ythibos.edi.application.fleet;

import io.github.ythibos.edi.domain.delivery.CheckedStep;
import io.github.ythibos.edi.domain.task.Task;

public record StepCheckedForTheCaptain(Task task, Task writer, CheckedStep checked) {
}
