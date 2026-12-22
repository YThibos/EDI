package io.github.ythibos.edi.application.fleet;

import java.util.List;

import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.ticket.StepsOfATicket;

public record TicketWaiting(StepsOfATicket steps) {

    public List<StepAfterLandingWaiting> openSteps() {
        return steps.open().stream().map(step -> new StepAfterLandingWaiting(sliceOf(step), step)).toList();
    }

    public Task sliceOf(StepAfterLanding step) {
        return steps.ticket().slices().stream().filter(slice -> slice.id().equals(step.task())).findFirst().orElseThrow();
    }

    public BoxOfStepsWaiting box() {
        return new BoxOfStepsWaiting(steps.call(), steps.ticket().key().toString(), steps.ticket().slices(), openSteps());
    }
}
