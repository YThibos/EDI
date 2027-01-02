package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.delivery.FactReading.Met;

public final class StepsAlreadyMet {

    private StepsAlreadyMet() {
    }

    public static List<StepGap> gapsIn(DeliveryNote note, FactReadings readings) {
        List<WrittenStep> steps = note.stepsAfterLanding();
        return IntStream.range(0, steps.size())
                .mapToObj(index -> alreadyMet(index + 1, steps.get(index), readings))
                .flatMap(Optional::stream)
                .toList();
    }

    private static Optional<StepGap> alreadyMet(int number, WrittenStep step, FactReadings readings) {
        return readings.of(step).filter(Met.class::isInstance).map(Met.class::cast)
                .map(met -> new StepGap(number, "is already met, since " + met.shownBy(), "drop it"));
    }
}
