package io.github.ythibos.edi.domain.primary;

import java.util.Objects;

import io.github.ythibos.edi.domain.reply.Reply;

public record TurnStop(TurnEnd end, Standing standing, TurnKind kind, Reply answer) {

    public TurnStop {
        Objects.requireNonNull(end, "A stop either ends its turn or holds it.");
        Objects.requireNonNull(standing, "A stop comes from a session of some standing.");
        Objects.requireNonNull(kind, "A stop ends or holds a turn of some kind.");
        Objects.requireNonNull(answer, "A stop carries the answer of its turn.");
    }

    public static TurnStop ofAnUnknownSession(Reply reply) {
        return new TurnStop(TurnEnd.ENDS, Standing.UNCLAIMED, TurnKind.UPKEEP, reply);
    }

    public boolean endsAReplyOfThePrimary() {
        return end == TurnEnd.ENDS && standing == Standing.PRIMARY;
    }

    public boolean answersTheCaptain() {
        return kind == TurnKind.TYPED;
    }
}
