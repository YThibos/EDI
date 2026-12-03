package io.github.ythibos.edi.application.fleet;

import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.task.Task;

public record StepAfterLandingWaiting(Task task, StepAfterLanding step) {
}
