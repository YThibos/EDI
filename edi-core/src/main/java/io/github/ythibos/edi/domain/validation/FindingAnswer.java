package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.Objects;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

public record FindingAnswer(Kind kind, String reason) {

    public FindingAnswer {
        Objects.requireNonNull(kind, "An answer is a fix or a dismissal.");
        reason = reason == null || reason.isBlank() ? null : reason.strip();
        if (kind == Kind.DISMISSED && reason == null) {
            throw new Refusal(Rule.VALIDATION_ANSWER, "A dismissal carries the reason the next review round reads: give it with --why.");
        }
        if (kind == Kind.FIXED && reason != null) {
            throw new Refusal(Rule.VALIDATION_ANSWER, "A fix carries no reason, the commit on top is its answer: give --why only with --dismiss.");
        }
    }

    public static FindingAnswer fixed() {
        return new FindingAnswer(Kind.FIXED, null);
    }

    public static FindingAnswer dismissed(String reason) {
        return new FindingAnswer(Kind.DISMISSED, reason);
    }

    public boolean isADismissal() {
        return kind == Kind.DISMISSED;
    }

    public String words() {
        return isADismissal() ? kind.word() + " because \"" + reason + "\"" : kind.word();
    }

    public enum Kind {
        FIXED("fixed"),
        DISMISSED("dismissed");

        private final String word;

        Kind(String word) {
            this.word = word;
        }

        public static Kind named(String word) {
            return Arrays.stream(values())
                    .filter(kind -> kind.word.equals(word))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("A finding is answered as fixed or dismissed, not " + word + "."));
        }

        public String word() {
            return word;
        }
    }
}
