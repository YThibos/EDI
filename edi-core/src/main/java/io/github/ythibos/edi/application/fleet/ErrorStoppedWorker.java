package io.github.ythibos.edi.application.fleet;

import java.time.Duration;

import io.github.ythibos.edi.domain.task.Task;

public record ErrorStoppedWorker(Task task, Duration stoppedFor) {
}
