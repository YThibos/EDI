package io.github.ythibos.edi.domain.visor;

import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record VisorSettings(boolean expressionsOn, Duration expressionShownFor, Map<Face, String> pictures) {

    public static final Duration SHOWN_FOR = Duration.ofSeconds(10);

    public VisorSettings {
        if (!expressionShownFor.isPositive()) {
            throw new IllegalArgumentException("visor.shownFor is " + expressionShownFor + ", while an expression is shown for longer than no time.");
        }
        pictures = Map.copyOf(pictures);
    }

    public static Face faceWithAPictureOfItsOwn(String word) {
        return facesWithAPictureOfTheirOwn()
                .filter(face -> face.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("\"" + word + "\" is no picture of the visor; its pictures are "
                        + facesWithAPictureOfTheirOwn().map(Face::word).collect(Collectors.joining(", ")) + "."));
    }

    public Optional<String> pictureOf(Face face) {
        return isSwitchedOn(face) ? Optional.ofNullable(pictures.get(face)) : Optional.empty();
    }

    private static Stream<Face> facesWithAPictureOfTheirOwn() {
        return Stream.concat(Arrays.stream(Expression.values()), Stream.of(Visor.SPEAKING));
    }

    private boolean isSwitchedOn(Face face) {
        return switch (face) {
            case Expression _ -> expressionsOn;
            case Visor _ -> true;
        };
    }
}
