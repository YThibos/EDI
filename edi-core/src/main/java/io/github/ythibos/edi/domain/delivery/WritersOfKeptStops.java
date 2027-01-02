package io.github.ythibos.edi.domain.delivery;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.event.DomainEvent.StopReplaced;
import io.github.ythibos.edi.domain.task.TaskId;

final class WritersOfKeptStops {

    private final Map<TaskId, List<StepAfterLanding>> listings = new HashMap<>();
    private final Map<CallKey, TaskId> writers = new HashMap<>();

    private WritersOfKeptStops() {
    }

    static WritersOfKeptStops among(List<DomainEvent> stepEvents) {
        WritersOfKeptStops kept = new WritersOfKeptStops();
        stepEvents.forEach(kept::follow);
        return kept;
    }

    StepAfterLanding withItsWriter(StepAfterLanding step) {
        return new StepAfterLanding(step.task(), step.number(), step.written(), writerOf(step));
    }

    private void follow(DomainEvent event) {
        switch (event) {
            case StepsAfterLandingListed listing -> listings.put(listing.task(), StepsOfALanding.numbered(listing));
            case StopReplaced replaced when replaced.because() == null -> followToTheSliceThatKeepsIt(replaced);
            default -> { }
        }
    }

    private void followToTheSliceThatKeepsIt(StopReplaced replaced) {
        stepOf(replaced.task(), step -> step.number() == replaced.step())
                .ifPresent(stop -> stepOf(replaced.by(), step -> stop.isKeptBy(step.written()))
                        .ifPresent(kept -> writers.put(kept.call(), writerOf(stop))));
    }

    private Optional<StepAfterLanding> stepOf(TaskId task, Predicate<StepAfterLanding> sought) {
        return listings.getOrDefault(task, List.of()).stream().filter(sought).findFirst();
    }

    private TaskId writerOf(StepAfterLanding step) {
        return writers.getOrDefault(step.call(), step.task());
    }
}
