package io.github.ythibos.edi.domain.task;

import java.util.Arrays;
import java.util.Locale;

public enum HoldKind {
    DECISION,
    DEFERRAL,
    APPROVAL,
    OUTSIDE,
    OUTAGE;

    public static HoldKind named(String word) {
        return Arrays.stream(values())
                .filter(kind -> kind.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A hold is a decision, deferral, approval, outside or outage, not " + word + "."));
    }

    public boolean waitsOnTheCaptain() {
        return this == DECISION || this == DEFERRAL || this == APPROVAL;
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
