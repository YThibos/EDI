package io.github.ythibos.edi.domain.validation;

import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;

public record CutOff(Cause cause, String reason) {

    public CutOff {
        Objects.requireNonNull(cause, "A review is cut off for a cause.");
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A review that is cut off says why.");
        }
    }

    public static CutOff bySilence(ReviewerKind reviewer, Duration silence) {
        return new CutOff(Cause.SILENCE, "the " + reviewer.words() + " wrote nothing for " + inWords(silence));
    }

    public static CutOff byARestartOfTheCore(ReviewerKind reviewer) {
        return new CutOff(Cause.CORE_RESTART, "the core restarted before the " + reviewer.words() + " reported");
    }

    public boolean isBySilence() {
        return cause == Cause.SILENCE;
    }

    private static String inWords(Duration silence) {
        return silence.toMinutes() == 1 ? "1 minute" : silence.toMinutes() + " minutes";
    }

    public enum Cause {
        SILENCE("silence"),
        CORE_RESTART("core-restart");

        private final String word;

        Cause(String word) {
            this.word = word;
        }

        public static Cause named(String word) {
            return Arrays.stream(values())
                    .filter(cause -> cause.word.equals(word))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("A review is cut off by silence or by a restart of the core, not by " + word + "."));
        }

        public String word() {
            return word;
        }
    }
}
