package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.delivery.FactReading.Met;

public final class StepsAlreadyMet {

    private StepsAlreadyMet() {
    }

    public static List<StepGap> gapsIn(DeliveryNote note, FactReadings readings, List<StepAfterLanding> openStops) {
        List<WrittenStep> steps = note.stepsAfterLanding();
        return IntStream.range(0, steps.size())
                .mapToObj(index -> alreadyMet(index + 1, steps.get(index), readings, openStops))
                .flatMap(Optional::stream)
                .toList();
    }

    private static Optional<StepGap> alreadyMet(int number, WrittenStep step, FactReadings readings, List<StepAfterLanding> openStops) {
        return readings.of(step).filter(Met.class::isInstance).map(Met.class::cast)
                .map(met -> new StepGap(number, "is already met, since " + met.shownBy(), howToDrop(step, openStops)));
    }

    private static String howToDrop(WrittenStep step, List<StepAfterLanding> openStops) {
        return openStops.stream().filter(stop -> stop.isKeptBy(step)).findFirst()
                .map(stop -> "drop it and name " + CodeSpans.around(stop.call().toString()) + " under `## " + StopsLeftOut.HEADING + "` with that as the reason")
                .orElse("drop it");
    }
}
