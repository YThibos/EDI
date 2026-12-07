package io.github.ythibos.edi.domain.board;

import java.time.Instant;
import java.util.Objects;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.rule.Rule;

public record BoardAnswer(BoardId board, int round, DecisionNumber decision, String verbatim, OptionKey option, DecisionNumber overtakenBy,
        Instant receivedAt, Instant settledAt, String refusedBecause) {

    public BoardAnswer {
        Objects.requireNonNull(board, "A board answer comes from a board.");
        Objects.requireNonNull(decision, "A board answer answers a decision.");
        Objects.requireNonNull(receivedAt, "A board answer records when it arrived.");
        verbatim = Objects.requireNonNullElse(verbatim, "").strip();
        if (verbatim.isEmpty()) {
            throw new IllegalArgumentException("A board answer records the captain's own words.");
        }
    }

    public static BoardAnswer received(BoardId board, int round, DecisionNumber decision, BoardPrompt prompt, DecisionCard card,
            Instant at) {
        return new BoardAnswer(board, round, decision, prompt.verbatim(), prompt.optionChosen(card).orElse(null), prompt.overtakerNamed().orElse(null),
                at, null, null);
    }

    public BoardAnswer settled(Instant at) {
        return new BoardAnswer(board, round, decision, verbatim, option, overtakenBy, receivedAt, at, null);
    }

    public BoardAnswer refused(String because, Instant at) {
        return new BoardAnswer(board, round, decision, verbatim, option, overtakenBy, receivedAt, at, because);
    }

    public boolean isSettled() {
        return settledAt != null;
    }

    public boolean repeats(CaptainAnswer recorded) {
        return recorded != null && recorded.channel() == AnswerChannel.BOARD && recorded.verbatim().equals(verbatim);
    }

    public void requireAClosingChoice() {
        if (option == null && overtakenBy == null) {
            throw new Refusal(Rule.BOARD_ANSWER, decision + " was not closed: the board's answer chose none of its options and named no decision that "
                    + "overtook it; the primary reads the captain's words and answers " + decision + ", closes it as overtaken or keeps it in the chat.");
        }
    }

    public String whatItAnswers() {
        if (overtakenBy != null) {
            return decision + " closed as overtaken by " + overtakenBy;
        }
        return option == null ? decision + " in the captain's words" : decision + " option " + option;
    }
}
