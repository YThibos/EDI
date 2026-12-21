package io.github.ythibos.edi.domain.plan;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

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

    public boolean isUnderway() {
        return hasASliceToFinish() && hasASliceThatStarted();
    }

    public long landed() {
        return count(SliceStanding::hasLanded);
    }

    public List<Integer> workingSlices() {
        return slices.stream().filter(SliceStanding::isWorking).map(standing -> standing.slice().number()).toList();
    }

    public Optional<SliceStanding> nextSlice() {
        return slices.stream().filter(SliceStanding::isWaitingToStart).findFirst();
    }

    public Map<String, Long> slicesByStage() {
        return slices.stream()
                .sorted(Comparator.comparing(standing -> standing.task().stage()))
                .collect(Collectors.groupingBy(SliceStanding::stageWord, LinkedHashMap::new, Collectors.counting()));
    }

    private boolean hasASliceToFinish() {
        return count(SliceStanding::isUnfinished) > 0;
    }

    private boolean hasASliceThatStarted() {
        return count(SliceStanding::hasStarted) > 0;
    }

    private long count(Predicate<SliceStanding> kind) {
        return slices.stream().filter(kind).count();
    }
}
