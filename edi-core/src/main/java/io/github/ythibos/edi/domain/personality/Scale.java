package io.github.ythibos.edi.domain.personality;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum Scale {

    HUMOUR("humour", ScaleDescriptions.HUMOUR),
    FORMALITY("formality", ScaleDescriptions.FORMALITY),
    VERBOSITY("verbosity", ScaleDescriptions.VERBOSITY),
    WARMTH("warmth", ScaleDescriptions.WARMTH),
    DIRECTNESS("directness", ScaleDescriptions.DIRECTNESS),
    INITIATIVE("initiative", ScaleDescriptions.INITIATIVE),
    DEPTH("depth", ScaleDescriptions.DEPTH),
    ENTHUSIASM("enthusiasm", ScaleDescriptions.ENTHUSIASM),
    FLAVOUR("flavour", ScaleDescriptions.FLAVOUR);

    private final String word;
    private final ScaleDescription description;

    Scale(String word, ScaleDescription description) {
        this.word = word;
        this.description = description;
    }

    public String word() {
        return word;
    }

    public ScaleDescription description() {
        return description;
    }

    public static Scale named(String word) {
        return Arrays.stream(values())
                .filter(scale -> scale.word.equals(word.toLowerCase(Locale.ROOT)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(word + " is not a personality scale; the scales are " + listed() + "."));
    }

    private static String listed() {
        return Arrays.stream(values()).map(Scale::word).collect(Collectors.joining(", "));
    }
}
