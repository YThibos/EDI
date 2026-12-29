package io.github.ythibos.edi.domain.ticket;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.RecordedEvent;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskStage;

public final class SliceCompletion {

    private static final Set<String> STEP_SETTLED = Set.of(StepAfterLandingClosed.class.getSimpleName(), StepAfterLandingChecked.class.getSimpleName());

    private SliceCompletion() {
    }

    public static boolean isComplete(Task ship, Optional<StepsOfALanding> landing) {
        return ship.stage() == TaskStage.DROPPED || ship.stage().hasMerged() && landing.filter(StepsOfALanding::waitsOnTheCaptain).isEmpty();
    }

    public static Instant momentOf(Task ship, List<StageReached> stages, List<RecordedEvent> timeline) {
        if (ship.stage() == TaskStage.DROPPED) {
            return ship.closed();
        }
        return Stream.of(Stream.of(ship.created()), mergedAt(stages), stepsSettledAt(timeline)).flatMap(moments -> moments)
                .max(Comparator.naturalOrder())
                .orElseThrow();
    }

    private static Stream<Instant> mergedAt(List<StageReached> stages) {
        return stages.stream().filter(reached -> reached.stage().hasMerged()).map(StageReached::at).limit(1);
    }

    private static Stream<Instant> stepsSettledAt(List<RecordedEvent> timeline) {
        return timeline.stream().filter(event -> STEP_SETTLED.contains(event.type())).map(RecordedEvent::at);
    }
}
