package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;

public sealed interface StepStanding {

    default boolean isOpen() {
        return switch (this) {
            case Waiting _, FailedItsCheck _, NotChecked _, PutBack _ -> true;
            case TickedByTheCaptain _, TickedOnACheck _ -> false;
        };
    }

    default boolean leavesACheckWithThePrimary() {
        return switch (this) {
            case Waiting _, FailedItsCheck _ -> true;
            case NotChecked _, PutBack _, TickedByTheCaptain _, TickedOnACheck _ -> false;
        };
    }

    static StepStanding after(StepCheck check) {
        return check.passed() ? new TickedOnACheck(check) : new FailedItsCheck(check);
    }

    record Waiting() implements StepStanding {
    }

    record TickedByTheCaptain() implements StepStanding {
    }

    record TickedOnACheck(StepCheck check) implements StepStanding {
    }

    record FailedItsCheck(StepCheck check) implements StepStanding {
    }

    record NotChecked(String because, Instant at) implements StepStanding {
    }

    record PutBack(StepCheck check) implements StepStanding {
    }
}
