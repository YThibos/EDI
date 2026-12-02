package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.Locale;

public enum ValidationRole {
    RECORD("of record"),
    SHADOW("in shadow");

    private final String words;

    ValidationRole(String words) {
        this.words = words;
    }

    public static ValidationRole named(String word) {
        return Arrays.stream(values())
                .filter(role -> role.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A validation's role is record or shadow, not " + word + "."));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String words() {
        return words;
    }
}
