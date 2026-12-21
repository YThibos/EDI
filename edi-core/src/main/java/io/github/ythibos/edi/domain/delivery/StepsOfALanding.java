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

public record StepsOfALanding(TaskId task, List<StepAfterLanding> steps, Set<Integer> closed, List<String> goodToKnow) {

    public StepsOfALanding {
        steps = List.copyOf(steps);
        closed = Set.copyOf(closed);
        goodToKnow = List.copyOf(goodToKnow);
    }

    public static List<StepsOfALanding> amongEvents(List<DomainEvent> stepEvents) {
        Map<TaskId, Set<Integer>> closedOfEachTask = closedOfEachTask(stepEvents);
        return latestListingOfEachTask(stepEvents).values().stream()
                .map(listing -> new StepsOfALanding(listing.task(), numbered(listing), closedOfEachTask.getOrDefault(listing.task(), Set.of()),
                        listing.goodToKnow()))
                .toList();
    }

    public CallKey call() {
        return new CallKey.OfTheSteps(task);
    }

    public List<StepAfterLanding> open() {
        return steps.stream().filter(step -> !isClosed(step)).toList();
    }

    public boolean isClosed(StepAfterLanding step) {
        return closed.contains(step.number());
    }

    public boolean waitsOnTheCaptain() {
        return !open().isEmpty();
    }

    public boolean listsAnyStep() {
        return !steps.isEmpty();
    }

    private static Map<TaskId, Set<Integer>> closedOfEachTask(List<DomainEvent> stepEvents) {
        return stepEvents.stream().filter(StepAfterLandingClosed.class::isInstance).map(StepAfterLandingClosed.class::cast)
                .collect(Collectors.groupingBy(StepAfterLandingClosed::task, Collectors.mapping(StepAfterLandingClosed::step, Collectors.toSet())));
    }

    private static Map<TaskId, StepsAfterLandingListed> latestListingOfEachTask(List<DomainEvent> stepEvents) {
        Map<TaskId, StepsAfterLandingListed> latest = new LinkedHashMap<>();
        stepEvents.stream().filter(StepsAfterLandingListed.class::isInstance).map(StepsAfterLandingListed.class::cast)
                .forEach(listing -> latest.put(listing.task(), listing));
        return latest;
    }

    private static List<StepAfterLanding> numbered(StepsAfterLandingListed listing) {
        return IntStream.range(0, listing.steps().size())
                .mapToObj(index -> new StepAfterLanding(listing.task(), index + 1, listing.steps().get(index)))
                .toList();
    }
}
