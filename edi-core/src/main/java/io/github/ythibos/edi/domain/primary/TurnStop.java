package io.github.ythibos.edi.domain.primary;

import java.util.Objects;

import io.github.ythibos.edi.domain.reply.Reply;

public record TurnStop(TurnEnd end, Standing standing, boolean typedByTheCaptain, Reply answer) {

    public TurnStop {
        Objects.requireNonNull(end, "A stop either ends its turn or holds it.");
        Objects.requireNonNull(standing, "A stop comes from a session of some standing.");
        Objects.requireNonNull(answer, "A stop carries the answer of its turn.");
    }

    public static TurnStop ofAnUnknownSession(Reply reply) {
        return new TurnStop(TurnEnd.ENDS, Standing.UNCLAIMED, false, reply);
    }

    public boolean endsAReplyOfThePrimary() {
        return end == TurnEnd.ENDS && standing == Standing.PRIMARY;
    }
}
