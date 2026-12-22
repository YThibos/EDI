package io.github.ythibos.edi.application.fleet;

import java.time.Duration;
import java.time.Instant;

import io.github.ythibos.edi.domain.task.Task;

public record ErrorStoppedWorker(Task task, Instant stoppedAt, Duration stoppedFor) {
}
