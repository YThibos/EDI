package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;

public enum StageName {
    REVIEW("Review"),
    VERIFY("Verify");

    private final String word;

    StageName(String word) {
        this.word = word;
    }

    public static StageName named(String word) {
        return Arrays.stream(values())
                .filter(stage -> stage.word.equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A validation stage is one of " + Arrays.toString(values()) + ", not " + word + "."));
    }

    public String word() {
        return word;
    }
}
