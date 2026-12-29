package io.github.ythibos.edi.domain.speech;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum EffectCharacter {
    EVEN,
    CIRCUITRY,
    ROOM;

    public static EffectCharacter named(String name) {
        return Arrays.stream(values()).filter(character -> character.word().equals(name.strip())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The effect's character is " + listed() + ", not \"" + name + "\"."));
    }

    public static String listed() {
        return Arrays.stream(values()).map(EffectCharacter::word).collect(Collectors.joining(", "));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
