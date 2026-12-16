package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.Locale;

public enum StepKind {
    TEST("Test:"),
    DO("Do:"),
    UNMARKED("");

    private final String marker;

    StepKind(String marker) {
        this.marker = marker;
    }

    public static StepKind named(String word) {
        return Arrays.stream(values())
                .filter(kind -> kind.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A step after the merge is a test, a do or unmarked, not " + word + "."));
    }

    static StepKind markedAtTheStartOf(String written) {
        return Arrays.stream(values()).filter(StepKind::isMarked).filter(kind -> written.startsWith(kind.marker)).findFirst().orElse(UNMARKED);
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String marker() {
        return marker;
    }

    public boolean isMarked() {
        return this != UNMARKED;
    }
}
