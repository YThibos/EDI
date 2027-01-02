package io.github.ythibos.edi.domain.delivery;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public enum StepKind {
    LOOK("Look", List.of("signed in", "looks", "reads", "own device")),
    WORD("Word", List.of("server", "credential", "database", "release", "root", "deletion", "another team")),
    CHECK("Check", List.of()),
    TEST("Test", List.of()),
    DO("Do", List.of()),
    UNMARKED("", List.of());

    private final String opener;
    private final List<String> reasons;

    StepKind(String opener, List<String> reasons) {
        this.opener = opener;
        this.reasons = reasons;
    }

    public static StepKind named(String word) {
        return Arrays.stream(values())
                .filter(kind -> kind.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A step after the merge is a look, a word, a check, a test, a do or unmarked, not " + word + "."));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String markerFor(String reason) {
        return needsAReason() ? opener + " (" + reason + "):" : opener + ":";
    }

    public List<String> reasons() {
        return reasons;
    }

    public String reasonsInWords() {
        List<String> quoted = reasons.stream().map(CodeSpans::around).toList();
        return String.join(", ", quoted.subList(0, quoted.size() - 1)) + " or " + quoted.getLast();
    }

    public boolean isAStop() {
        return asWrittenToday() == LOOK;
    }

    public boolean asksForTheCaptainsWord() {
        return this == WORD;
    }

    public boolean isMarked() {
        return this != UNMARKED;
    }

    String opener() {
        return opener;
    }

    boolean needsAReason() {
        return !reasons.isEmpty();
    }

    boolean saysWhomItNeeds() {
        return this == LOOK || this == WORD || this == CHECK;
    }

    boolean mayAskTheSameAs(StepKind other) {
        return !isMarked() || !other.isMarked() || asWrittenToday() == other.asWrittenToday();
    }

    private StepKind asWrittenToday() {
        return switch (this) {
            case TEST -> LOOK;
            case DO -> WORD;
            case LOOK, WORD, CHECK, UNMARKED -> this;
        };
    }
}
