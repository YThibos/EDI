package io.github.ythibos.edi.domain.primary;

import java.time.Instant;
import java.util.Objects;

import io.github.ythibos.edi.domain.reply.Reply;

public record PrimaryTurn(Instant startedAt, int stopsBlocked, Reply answer) {

    public PrimaryTurn {
        Objects.requireNonNull(startedAt, "A turn records when its prompt arrived.");
        if (stopsBlocked < 0) {
            throw new IllegalArgumentException("A turn's count of blocked stops is never negative.");
        }
    }

    public static PrimaryTurn startedAt(Instant at) {
        return new PrimaryTurn(at, 0, null);
    }

    public boolean isAtItsFirstStop() {
        return stopsBlocked == 0;
    }

    public PrimaryTurn stopHeld(TurnEnd hold, Reply reply) {
        return new PrimaryTurn(startedAt, stopsBlocked + 1, keepsAsItsAnswer(hold) ? reply : answer);
    }

    public Reply answerEndedBy(Reply last) {
        return answer == null ? last : answer;
    }

    private boolean keepsAsItsAnswer(TurnEnd hold) {
        return answer == null && !hold.rewritesTheReply();
    }
}
