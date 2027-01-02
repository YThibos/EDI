package io.github.ythibos.edi.domain.primary;

import java.util.Optional;

public enum TurnEnd {
    ENDS(""),
    LAYS_OUT_THE_REPLY("The captain numbered three asks or more and the reply holds no rendered heading: render one per topic with edi heading,"
            + " answer each topic under its own as the edi-reply skill says, then stop."),
    CARRIES_THE_ANSWERS("An answered decision has not reached the worker waiting on its question: carry each answer below, then stop."),
    STARTS_THE_WAIT("Work is in flight and no wake stream is live: start edi wait --follow alone with the Monitor tool, then stop."),
    LISTENS_WHILE_IDLE("No wake stream is live, so no wake would reach this session: start edi wait --follow alone with the Monitor tool, then stop.");

    static final int MOST_BLOCKED_STOPS = 3;

    private final String instruction;

    TurnEnd(String instruction) {
        this.instruction = instruction;
    }

    public static TurnEnd of(PrimaryTurn turn, TurnCircumstances circumstances) {
        if (turn == null) {
            return ENDS;
        }
        return heldBy(turn, circumstances).orElse(ENDS);
    }

    public boolean holdsTheStop() {
        return this != ENDS;
    }

    public boolean rewritesTheReply() {
        return this == LAYS_OUT_THE_REPLY;
    }

    public boolean asksAnIdleSessionToListen() {
        return this == LISTENS_WHILE_IDLE;
    }

    public String instruction() {
        return instruction;
    }

    private static Optional<TurnEnd> heldBy(PrimaryTurn turn, TurnCircumstances circumstances) {
        if (turn.stopsBlocked() >= MOST_BLOCKED_STOPS) {
            return Optional.empty();
        }
        if (turn.isAtItsFirstStop() && circumstances.headingsMissing()) {
            return Optional.of(LAYS_OUT_THE_REPLY);
        }
        if (circumstances.answerUndelivered()) {
            return Optional.of(CARRIES_THE_ANSWERS);
        }
        if (circumstances.leaveWorkUnheard()) {
            return Optional.of(STARTS_THE_WAIT);
        }
        return circumstances.leaveAnIdleSessionNotListening() ? Optional.of(LISTENS_WHILE_IDLE) : Optional.empty();
    }
}
