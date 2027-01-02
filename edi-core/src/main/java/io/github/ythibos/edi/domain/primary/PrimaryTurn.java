package io.github.ythibos.edi.domain.primary;

import java.time.Instant;
import java.util.Objects;

import io.github.ythibos.edi.domain.reply.Reply;

public record PrimaryTurn(PromptId promptId, Instant startedAt, TurnKind kind, int stopsBlocked, Reply answer) {

    public PrimaryTurn {
        Objects.requireNonNull(promptId, "A turn records the prompt id of the prompt that started it, unnamed when Claude Code gave none.");
        Objects.requireNonNull(startedAt, "A turn records when its prompt arrived.");
        Objects.requireNonNull(kind, "A turn is of the kind of what its reply answers.");
        if (stopsBlocked < 0) {
            throw new IllegalArgumentException("A turn's count of blocked stops is never negative.");
        }
    }

    public static PrimaryTurn startedBy(PromptId promptId, TurnKind kind, Instant at) {
        return new PrimaryTurn(promptId, at, kind, 0, null);
    }

    public PrimaryTurn joinedBy(TurnKind joining) {
        return joining.isMorePressingThan(kind) ? new PrimaryTurn(promptId, startedAt, joining, stopsBlocked, null) : this;
    }

    public PrimaryTurn raisedTo(TurnKind known) {
        return new PrimaryTurn(promptId, startedAt, kind.orTheMorePressing(known), stopsBlocked, answer);
    }

    public PrimaryTurn countedAsTypedAt(Instant at) {
        return startedAt.equals(at) ? raisedTo(TurnKind.TYPED) : startedBy(promptId, TurnKind.TYPED, at);
    }

    public boolean isTypedByTheCaptain() {
        return kind == TurnKind.TYPED;
    }

    public boolean startedAfter(Instant at) {
        return startedAt.isAfter(at);
    }

    public boolean runsOn(PromptId id) {
        return promptId.namesTheSameTurnAs(id);
    }

    public boolean isNotTheTurnOf(PromptId id) {
        return promptId.namesAnotherTurnThan(id);
    }

    public boolean isAtItsFirstStop() {
        return stopsBlocked == 0;
    }

    public PrimaryTurn stopHeld(TurnEnd hold, Reply reply) {
        return new PrimaryTurn(promptId, startedAt, kind, stopsBlocked + 1, keepsAsItsAnswer(hold) ? reply : answer);
    }

    public Reply answerEndedBy(Reply last) {
        return answer == null ? last : answer;
    }

    private boolean keepsAsItsAnswer(TurnEnd hold) {
        return answer == null && !hold.rewritesTheReply();
    }
}
