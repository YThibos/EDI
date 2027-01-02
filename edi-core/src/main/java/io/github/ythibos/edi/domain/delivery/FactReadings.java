package io.github.ythibos.edi.domain.delivery;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

public record FactReadings(Map<String, FactReading> readings) {

    public static final FactReadings NONE = new FactReadings(Map.of());

    public FactReadings {
        readings = Map.copyOf(readings);
    }

    public static FactReadings of(Collection<WrittenStep> steps, Function<String, FactReading> reader) {
        Map<String, FactReading> readings = new LinkedHashMap<>();
        steps.stream().map(WrittenStep::fact).filter(Objects::nonNull).distinct().forEach(fact -> readings.put(fact, reader.apply(fact)));
        return new FactReadings(readings);
    }

    public Optional<FactReading> of(WrittenStep step) {
        return Optional.ofNullable(step.fact()).map(readings::get);
    }
}
