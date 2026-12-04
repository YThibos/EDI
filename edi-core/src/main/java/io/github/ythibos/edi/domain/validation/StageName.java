package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.Locale;

public enum StageName {
    BASE_SYNC("BaseSync"),
    REVIEW("Review"),
    VERIFY("Verify"),
    PUBLISH("Publish");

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

    public static StageName keyed(String keyWord) {
        return Arrays.stream(values())
                .filter(stage -> stage.keyWord().equals(keyWord))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A finding's key opens with the stage that raised it, not " + keyWord + "."));
    }

    public String word() {
        return word;
    }

    public String keyWord() {
        return word.toLowerCase(Locale.ROOT);
    }

    public boolean isAnsweredByTheWorker() {
        return this == REVIEW || this == VERIFY;
    }
}
