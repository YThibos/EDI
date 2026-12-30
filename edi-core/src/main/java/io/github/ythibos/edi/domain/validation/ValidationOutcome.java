package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.List;

public enum ValidationOutcome {
    RUNNING("running"),
    AWAITING_THE_WORKER("awaiting the worker"),
    AWAITING_THE_CAPTAIN("awaiting the captain"),
    PASSED("passed"),
    FAILED("failed"),
    SUPERSEDED("superseded");

    private final String words;

    ValidationOutcome(String words) {
        this.words = words;
    }

    public static ValidationOutcome named(String words) {
        return Arrays.stream(values())
                .filter(outcome -> outcome.words.equals(words))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A validation's outcome is one of " + Arrays.toString(values()) + ", not " + words + "."));
    }

    public String words() {
        return words;
    }

    public static List<String> wordsUnderWay() {
        return Arrays.stream(values()).filter(ValidationOutcome::isUnderWay).map(ValidationOutcome::words).toList();
    }

    public boolean isUnderWay() {
        return switch (this) {
            case RUNNING, AWAITING_THE_WORKER, AWAITING_THE_CAPTAIN -> true;
            case PASSED, FAILED, SUPERSEDED -> false;
        };
    }
}
