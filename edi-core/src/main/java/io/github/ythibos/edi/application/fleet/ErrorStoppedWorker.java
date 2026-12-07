package io.github.ythibos.edi.application.fleet;

import java.time.Duration;

import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.Worker;

public record ErrorStoppedWorker(Task task, Worker worker, Duration stoppedFor) {

    public ErrorStop stop() {
        return worker.errorStop();
    }
}
