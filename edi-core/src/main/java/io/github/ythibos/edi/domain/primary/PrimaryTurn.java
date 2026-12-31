package io.github.ythibos.edi.domain.primary;

import java.time.Instant;
import java.util.Objects;

import io.github.ythibos.edi.domain.reply.Reply;

public record PrimaryTurn(PromptId promptId, Instant startedAt, boolean typedByTheCaptain, int stopsBlocked, Reply answer) {

    public PrimaryTurn {
        Objects.requireNonNull(promptId, "A turn records the prompt id of the prompt that started it, unnamed when Claude Code gave none.");
        Objects.requireNonNull(startedAt, "A turn records when its prompt arrived.");
        if (stopsBlocked < 0) {
            throw new IllegalArgumentException("A turn's count of blocked stops is never negative.");
        }
    }

    public static PrimaryTurn startedBy(PromptId promptId, boolean typedByTheCaptain, Instant at) {
        return new PrimaryTurn(promptId, at, typedByTheCaptain, 0, null);
    }

    public PrimaryTurn countedAsTypedAt(Instant at) {
        return startedAt.equals(at) ? new PrimaryTurn(promptId, startedAt, true, stopsBlocked, answer) : startedBy(promptId, true, at);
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
        return new PrimaryTurn(promptId, startedAt, typedByTheCaptain, stopsBlocked + 1, keepsAsItsAnswer(hold) ? reply : answer);
    }

    public Reply answerEndedBy(Reply last) {
        return answer == null ? last : answer;
    }

    private boolean keepsAsItsAnswer(TurnEnd hold) {
        return answer == null && !hold.rewritesTheReply();
    }
}
