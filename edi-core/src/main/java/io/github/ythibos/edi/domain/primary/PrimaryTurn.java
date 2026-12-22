package io.github.ythibos.edi.domain.primary;

import java.time.Instant;
import java.util.Objects;

public record PrimaryTurn(Instant startedAt, int stopsBlocked) {

    public PrimaryTurn {
        Objects.requireNonNull(startedAt, "A turn records when its prompt arrived.");
        if (stopsBlocked < 0) {
            throw new IllegalArgumentException("A turn's count of blocked stops is never negative.");
        }
    }

    public static PrimaryTurn startedAt(Instant at) {
        return new PrimaryTurn(at, 0);
    }

    public boolean isAtItsFirstStop() {
        return stopsBlocked == 0;
    }

    public PrimaryTurn stopBlocked() {
        return new PrimaryTurn(startedAt, stopsBlocked + 1);
    }
}
