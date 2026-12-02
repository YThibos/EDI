package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.Locale;

public enum FindingSeverity {
    ERROR,
    WARNING,
    INFO;

    public static FindingSeverity named(String word) {
        return Arrays.stream(values())
                .filter(severity -> severity.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A finding's severity is error, warning or info, not " + word + "."));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
