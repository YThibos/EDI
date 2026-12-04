package io.github.ythibos.edi.domain.look;

import java.util.Arrays;
import java.util.Locale;

public enum LookSource {
    REPORT,
    PAGE;

    public static LookSource named(String word) {
        return Arrays.stream(values())
                .filter(source -> source.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The captain looks at a report or at the console page, not at " + word + "."));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
