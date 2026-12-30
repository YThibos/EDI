package io.github.ythibos.edi.domain.call;

import io.github.ythibos.edi.domain.AsciiCharacters;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;

public sealed interface CallKey {

    String STEP = "step:";
    String STEPS = "steps:";
    String TICKET = "ticket:";
    int MOST_STEP_DIGITS = 3;

    static CallKey parse(String text) {
        String written = text == null ? "" : text.strip();
        if (written.startsWith(STEP) && isStep(written.substring(STEP.length()))) {
            return step(written.substring(STEP.length()));
        }
        if (written.startsWith(STEPS) && TaskId.isWritten(written.substring(STEPS.length()))) {
            return new OfTheSteps(new TaskId(written.substring(STEPS.length())));
        }
        if (written.startsWith(TICKET) && isWorkKey(written.substring(TICKET.length()))) {
            return new OfATicket(WorkKey.parse(written.substring(TICKET.length())));
        }
        throw new IllegalArgumentException("A call on the captain's list is step:<task>:<number>, steps:<task> or ticket:<key>, such as steps:fit-the-lamp: " + text);
    }

    static OfAStep parseStep(String text) {
        if (parse(text) instanceof OfAStep step) {
            return step;
        }
        throw new IllegalArgumentException("A check settles one step at a time, named step:<task>:<number>, such as step:fit-the-lamp:1: " + text);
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
