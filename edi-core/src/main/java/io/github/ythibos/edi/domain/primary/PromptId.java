package io.github.ythibos.edi.domain.primary;

import java.util.Objects;

public record PromptId(String value) {

    public static final PromptId UNNAMED = new PromptId("");

    public PromptId {
        value = Objects.requireNonNullElse(value, "").strip();
    }

    public boolean isNamed() {
        return !value.isEmpty();
    }

    public boolean namesTheSameTurnAs(PromptId other) {
        return isNamed() && equals(other);
    }

    public boolean namesAnotherTurnThan(PromptId other) {
        return isNamed() && other.isNamed() && !equals(other);
    }
}
