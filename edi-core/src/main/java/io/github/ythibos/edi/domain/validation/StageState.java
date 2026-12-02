package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.Locale;

public enum StageState {
    RUNNING,
    PASSED,
    FAILED;

    public static StageState named(String word) {
        return Arrays.stream(values())
                .filter(state -> state.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A validation stage is running, passed or failed, not " + word + "."));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
