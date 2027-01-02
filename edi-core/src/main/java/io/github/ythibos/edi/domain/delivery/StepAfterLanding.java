package io.github.ythibos.edi.domain.delivery;

import java.util.List;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.task.TaskId;

public record StepAfterLanding(TaskId task, int number, WrittenStep written, TaskId writtenBy) {

    public StepAfterLanding(TaskId task, int number, WrittenStep written) {
        this(task, number, written, task);
    }

    public CallKey call() {
        return new CallKey.OfAStep(task, number);
    }

    public boolean isAStop() {
        return written.kind().isAStop();
    }

    public boolean asksForTheCaptainsWord() {
        return written.kind().asksForTheCaptainsWord();
    }

    public boolean isKeptBy(WrittenStep step) {
        return step.kind().isAStop() && written.asksTheSameAs(step);
    }

    public String wording() {
        return written.wording();
    }

    public static List<StepAfterLanding> openAmong(List<DomainEvent> stepEvents) {
        return StepsOfALanding.amongEvents(stepEvents).stream().flatMap(landing -> landing.open().stream()).toList();
    }
}
