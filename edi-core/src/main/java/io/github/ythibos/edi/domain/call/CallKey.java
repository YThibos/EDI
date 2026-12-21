package io.github.ythibos.edi.domain.call;

import io.github.ythibos.edi.domain.AsciiCharacters;
import io.github.ythibos.edi.domain.board.BoardId;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;

public sealed interface CallKey {

    String BOARD = "board:";
    String REVIEW = "review:";
    String STEP = "step:";
    String STEPS = "steps:";
    String TICKET = "ticket:";
    int MOST_BOARD_DIGITS = 18;
    int MOST_STEP_DIGITS = 3;

    static CallKey parse(String text) {
        String written = text == null ? "" : text.strip();
        if (DecisionNumber.isWritten(written)) {
            return new OfADecision(DecisionNumber.parse(written));
        }
        if (written.startsWith(BOARD) && isBoardNumber(written.substring(BOARD.length()))) {
            return new OfABoard(new BoardId(Long.parseLong(written.substring(BOARD.length()))));
        }
        if (written.startsWith(REVIEW) && TaskId.isWritten(written.substring(REVIEW.length()))) {
            return new OfAReview(new TaskId(written.substring(REVIEW.length())));
        }
        if (written.startsWith(STEP) && isStep(written.substring(STEP.length()))) {
            return step(written.substring(STEP.length()));
        }
        if (written.startsWith(STEPS) && TaskId.isWritten(written.substring(STEPS.length()))) {
            return new OfTheSteps(new TaskId(written.substring(STEPS.length())));
        }
        if (written.startsWith(TICKET) && isWorkKey(written.substring(TICKET.length()))) {
            return new OfATicket(WorkKey.parse(written.substring(TICKET.length())));
        }
        throw new IllegalArgumentException("A call on the captain's list is a D number, board:<number>, review:<task>, step:<task>:<number>, steps:<task>"
                + " or ticket:<key>, such as D58: " + text);
    }

    private static boolean isWorkKey(String written) {
        return WorkKey.opening(written).filter(key -> key.toString().equals(written)).isPresent();
    }

    private static boolean isStep(String written) {
        int separator = written.lastIndexOf(':');
        return separator > 0 && TaskId.isWritten(written.substring(0, separator)) && isStepNumber(written.substring(separator + 1));
    }

    private static boolean isStepNumber(String digits) {
        return !digits.isEmpty() && digits.length() <= MOST_STEP_DIGITS && AsciiCharacters.isDigits(digits) && Integer.parseInt(digits) > 0;
    }

    private static CallKey step(String written) {
        int separator = written.lastIndexOf(':');
        return new OfAStep(new TaskId(written.substring(0, separator)), Integer.parseInt(written.substring(separator + 1)));
    }

    private static boolean isBoardNumber(String digits) {
        return !digits.isEmpty() && digits.length() <= MOST_BOARD_DIGITS && AsciiCharacters.isDigits(digits) && Long.parseLong(digits) > 0;
    }

    record OfADecision(DecisionNumber number) implements CallKey {

        @Override
        public String toString() {
            return number.toString();
        }
    }

    record OfABoard(BoardId board) implements CallKey {

        @Override
        public String toString() {
            return BOARD + board;
        }
    }

    record OfAReview(TaskId task) implements CallKey {

        @Override
        public String toString() {
            return REVIEW + task.value();
        }
    }

    record OfAStep(TaskId task, int number) implements CallKey {

        @Override
        public String toString() {
            return STEP + task.value() + ":" + number;
        }
    }

    record OfTheSteps(TaskId task) implements CallKey {

        @Override
        public String toString() {
            return STEPS + task.value();
        }
    }

    record OfATicket(WorkKey key) implements CallKey {

        @Override
        public String toString() {
            return TICKET + key;
        }
    }
}
