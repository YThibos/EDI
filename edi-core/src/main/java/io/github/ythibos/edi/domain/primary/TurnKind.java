package io.github.ythibos.edi.domain.primary;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum TurnKind {
    TYPED,
    WORKER_NEEDS_YOU,
    WORKER_DONE,
    OTHER_NEWS,
    FOLLOW_UP,
    UPKEEP;

    public static Optional<TurnKind> called(String word) {
        return Arrays.stream(values()).filter(kind -> kind.word().equals(word)).findFirst();
    }

    public boolean isMorePressingThan(TurnKind other) {
        return compareTo(other) < 0;
    }

    public TurnKind orTheMorePressing(TurnKind other) {
        return other.isMorePressingThan(this) ? other : this;
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
