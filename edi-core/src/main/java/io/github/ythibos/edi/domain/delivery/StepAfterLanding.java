package io.github.ythibos.edi.domain.delivery;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.task.TaskId;

public record StepAfterLanding(TaskId task, int number, WrittenStep written) {

    public CallKey call() {
        return new CallKey.OfAStep(task, number);
    }

    public String wording() {
        return written.wording();
    }

    public static List<StepAfterLanding> openAmong(List<DomainEvent> stepEvents) {
        Set<StepKey> closedKeys = stepEvents.stream().filter(StepAfterLandingClosed.class::isInstance).map(StepAfterLandingClosed.class::cast)
                .map(step -> new StepKey(step.task(), step.step())).collect(Collectors.toSet());
        return latestListingOfEachTask(stepEvents).values().stream()
                .flatMap(listing -> numbered(listing).stream())
                .filter(step -> !closedKeys.contains(new StepKey(step.task(), step.number())))
                .toList();
    }

    private static List<StepAfterLanding> numbered(StepsAfterLandingListed listing) {
        return IntStream.range(0, listing.steps().size())
                .mapToObj(index -> new StepAfterLanding(listing.task(), index + 1, listing.steps().get(index)))
                .toList();
    }

    private static Map<TaskId, StepsAfterLandingListed> latestListingOfEachTask(List<DomainEvent> stepEvents) {
        Map<TaskId, StepsAfterLandingListed> latest = new LinkedHashMap<>();
        stepEvents.stream().filter(StepsAfterLandingListed.class::isInstance).map(StepsAfterLandingListed.class::cast)
                .forEach(listing -> latest.put(listing.task(), listing));
        return latest;
    }

    private record StepKey(TaskId task, int number) {
    }
}
