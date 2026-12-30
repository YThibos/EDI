package io.github.ythibos.edi.domain.ticket;

import java.time.Instant;
import java.util.List;

import io.github.ythibos.edi.domain.delivery.RecordedStepEvent;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskStage;

public record SliceCompletion(Task ship, List<StageReached> stages, List<RecordedStepEvent> stepEvents) {

    public SliceCompletion {
        stages = List.copyOf(stages);
        stepEvents = List.copyOf(stepEvents);
    }

    public boolean stoodBefore(Instant moment) {
        return ship.stage() == TaskStage.DROPPED
                ? ship.closed().isBefore(moment)
                : ship.stage().hasMerged() && mergedAt().isBefore(moment) && nothingWaitedOnTheCaptainBefore(moment);
    }

    private Instant mergedAt() {
        return stages.stream().filter(reached -> reached.stage().hasMerged()).map(StageReached::at).findFirst().orElse(ship.created());
    }

    private boolean nothingWaitedOnTheCaptainBefore(Instant moment) {
        return StepsOfALanding.amongEvents(stepEventsBefore(moment)).stream().noneMatch(StepsOfALanding::waitsOnTheCaptain);
    }

    private List<DomainEvent> stepEventsBefore(Instant moment) {
        return stepEvents.stream().filter(recorded -> recorded.at().isBefore(moment)).map(RecordedStepEvent::event).toList();
    }
}
