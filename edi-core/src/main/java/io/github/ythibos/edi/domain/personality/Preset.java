package io.github.ythibos.edi.domain.personality;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

public enum Preset implements PersonalityChange {

    BALANCED("Balanced", Personality.of(3, 3, 3, 3, 3, 3, 3, 3, 3)),
    PLAIN("Plain", Personality.of(1, 3, 2, 2, 4, 2, 3, 1, 1)),
    DEMO("Demo", Personality.of(3, 4, 3, 3, 3, 3, 3, 3, 4));

    private final String title;
    private final Personality personality;

    Preset(String title, Personality personality) {
        this.title = title;
        this.personality = personality;
    }

    public String title() {
        return title;
    }

    public String word() {
        return title.toLowerCase(Locale.ROOT);
    }

    public Personality personality() {
        return personality;
    }

    public static Optional<Preset> named(String word) {
        return Arrays.stream(values()).filter(preset -> preset.word().equals(word.toLowerCase(Locale.ROOT))).findFirst();
    }

    public static String listed() {
        return Arrays.stream(values()).map(Preset::word).collect(Collectors.joining(", "));
    }

    @Override
    public Personality appliedTo(Personality own) {
        return personality;
    }
}
