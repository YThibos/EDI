package io.github.ythibos.edi.application.fleet;

import java.util.List;

import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.task.Task;

public record MergedDeliveryWaiting(Task task, StepsOfALanding steps) {

    public List<StepAfterLandingWaiting> openSteps() {
        return steps.open().stream().map(step -> new StepAfterLandingWaiting(task, step)).toList();
    }
}
