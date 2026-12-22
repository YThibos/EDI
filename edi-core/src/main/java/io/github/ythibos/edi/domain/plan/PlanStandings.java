package io.github.ythibos.edi.domain.plan;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.task.TaskId;

public record PlanStandings(Plan plan, List<SliceStanding> slices) {

    public PlanStandings {
        slices = List.copyOf(slices);
    }

    public List<SliceStanding> eligible() {
        return slices.stream().filter(SliceStanding::isEligible).toList();
    }

    public long freePlaces() {
        return Math.max(0, plan.heading().capacity() - slices.stream().filter(SliceStanding::takesAPlace).count());
    }

    public long landed() {
        return slices.stream().filter(SliceStanding::hasLanded).count();
    }

    public List<Integer> workingSlices() {
        return slices.stream().filter(SliceStanding::isWorking).map(standing -> standing.slice().number()).toList();
    }

    public Optional<SliceStanding> nextSlice() {
        return slices.stream().filter(SliceStanding::isWaitingToStart).findFirst();
    }

    public boolean canStart(SliceStanding slice) {
        return slice.isEligible() && freePlaces() > 0;
    }

    public Optional<SliceStanding> awaitedBy(SliceStanding slice) {
        if (!slice.stillWaitsInThePlan(plan)) {
            return Optional.empty();
        }
        return plan.taskAwaitedBy(slice.slice()).flatMap(this::standingOf);
    }

    public Map<String, Long> slicesByStage() {
        return slices.stream()
                .sorted(Comparator.comparing(standing -> standing.task().stage()))
                .collect(Collectors.groupingBy(SliceStanding::stageWord, LinkedHashMap::new, Collectors.counting()));
    }

    private Optional<SliceStanding> standingOf(TaskId task) {
        return slices.stream().filter(standing -> standing.task().id().equals(task)).findFirst();
    }
}
