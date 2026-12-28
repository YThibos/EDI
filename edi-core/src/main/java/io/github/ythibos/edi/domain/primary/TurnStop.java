package io.github.ythibos.edi.domain.primary;

import java.util.Objects;

public record TurnStop(TurnEnd end, Standing standing, boolean typedByTheCaptain) {

    public static final TurnStop OF_AN_UNKNOWN_SESSION = new TurnStop(TurnEnd.ENDS, Standing.UNCLAIMED, false);

    public TurnStop {
        Objects.requireNonNull(end, "A stop either ends its turn or holds it.");
        Objects.requireNonNull(standing, "A stop comes from a session of some standing.");
    }

    public boolean endsAReplyOfThePrimary() {
        return end == TurnEnd.ENDS && standing == Standing.PRIMARY;
    }
}
