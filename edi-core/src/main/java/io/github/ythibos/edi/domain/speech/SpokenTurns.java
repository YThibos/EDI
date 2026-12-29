package io.github.ythibos.edi.domain.speech;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.primary.TurnStop;

public enum SpokenTurns {
    TYPED_TURNS,
    EVERY_TURN;

    public static final SpokenTurns UNNAMED = TYPED_TURNS;

    public static SpokenTurns named(String name) {
        return Arrays.stream(values()).filter(turns -> turns.configurationName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("speech.speaks holds \"" + name + "\", which is not a choice of the turns spoken: "
                        + Arrays.stream(values()).map(SpokenTurns::configurationName).collect(Collectors.joining(" or ")) + "."));
    }

    public String configurationName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public boolean include(TurnStop stop) {
        return this == EVERY_TURN || stop.typedByTheCaptain();
    }
}
