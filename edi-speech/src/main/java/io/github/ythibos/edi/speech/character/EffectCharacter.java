package io.github.ythibos.edi.speech.character;

import java.util.Arrays;
import java.util.Locale;

public enum EffectCharacter {
    EVEN(1, 1, 1, 1),
    CIRCUITRY(0.5, 1.6, 1.6, 0.5),
    ROOM(1.6, 0.5, 0.5, 1.6);

    private final double flanger;
    private final double comb;
    private final double ringModulation;
    private final double room;

    EffectCharacter(double flanger, double comb, double ringModulation, double room) {
        this.flanger = flanger;
        this.comb = comb;
        this.ringModulation = ringModulation;
        this.room = room;
    }

    public static EffectCharacter named(String name) {
        return Arrays.stream(values()).filter(character -> character.word().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("the effect's character is even, circuitry or room, not " + name));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    double flanger() {
        return flanger;
    }

    double comb() {
        return comb;
    }

    double ringModulation() {
        return ringModulation;
    }

    double room() {
        return room;
    }
}
