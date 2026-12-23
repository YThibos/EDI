package io.github.ythibos.edi.application.fleet;

import java.util.List;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.task.Task;

public record BoxOfStepsWaiting(CallKey call, String title, List<Task> tasks, List<StepAfterLandingWaiting> openSteps) {

    public BoxOfStepsWaiting {
        tasks = List.copyOf(tasks);
        openSteps = List.copyOf(openSteps);
    }

    public int open() {
        return openSteps.size();
    }
}
