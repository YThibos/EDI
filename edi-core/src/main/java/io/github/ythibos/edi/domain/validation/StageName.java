package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum StageName {
    BASE_SYNC("BaseSync"),
    REVIEW("Review"),
    VERIFY("Verify"),
    PUBLISH("Publish"),
    CHECKS("Checks");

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

    public boolean readsThePinnedHead() {
        return this == REVIEW || this == VERIFY;
    }

    public boolean isAnsweredByTheWorker() {
        return whyItTakesNoAnswer().isEmpty();
    }

    public Optional<String> whyItTakesNoAnswer() {
        return switch (this) {
            case BASE_SYNC -> Optional.of(word + " is answered by merging the target, never with an answer.");
            case PUBLISH -> Optional.of(word + " takes no answer: its finding names a cause outside the head, so fix that cause and validate again.");
            case CHECKS -> Optional.of(word + " is answered by a head whose request passes them, never with an answer: commit the fix on top and"
                    + " validate again.");
            case REVIEW, VERIFY -> Optional.empty();
        };
    }
}
