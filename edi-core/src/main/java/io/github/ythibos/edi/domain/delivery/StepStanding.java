package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;
import java.util.Optional;

import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingNotChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingPutBack;

public sealed interface StepStanding {

    default boolean isOpen() {
        return switch (this) {
            case Waiting _, FailedItsCheck _, NotChecked _, PutBack _, WordGiven _, TheCaptainsToDo _, PutOff _ -> true;
            case TickedByTheCaptain _, TickedOnACheck _, TickedOnAFact _, Replaced _ -> false;
        };
    }

    default boolean isTicked() {
        return this instanceof TickedByTheCaptain || evidenceThatTicked().isPresent();
    }

    default boolean leavesACheckWithThePrimary() {
        return switch (this) {
            case Waiting _, FailedItsCheck _ -> true;
            case NotChecked _, PutBack _, WordGiven _, TheCaptainsToDo _, PutOff _, TickedByTheCaptain _, TickedOnACheck _, TickedOnAFact _, Replaced _ -> false;
        };
    }

    default Optional<StepEvidence> evidenceThatTicked() {
        return switch (this) {
            case TickedOnACheck(StepCheck check) -> Optional.of(check);
            case TickedOnAFact(MetFact met) -> Optional.of(met);
            case Waiting _, FailedItsCheck _, NotChecked _, PutBack _, WordGiven _, TheCaptainsToDo _, PutOff _, TickedByTheCaptain _, Replaced _ -> Optional.empty();
        };
    }

    default Optional<DomainEvent> carriedOnto(StepAfterLanding step) {
        return switch (this) {
            case FailedItsCheck(StepCheck check) -> Optional.of(new StepAfterLandingChecked(step.task(), step.number(), check));
            case NotChecked(String because, Instant at) -> Optional.of(new StepAfterLandingNotChecked(step.task(), step.number(), because, at));
            case PutBack(StepEvidence evidence) -> Optional.of(new StepAfterLandingPutBack(step.task(), step.number(), evidence));
            case Replaced(StepStanding before) -> before.carriedOnto(step);
            case Waiting _, WordGiven _, TheCaptainsToDo _, PutOff _, TickedByTheCaptain _, TickedOnACheck _, TickedOnAFact _ -> Optional.empty();
        };
    }

    default StepStanding beforeHisAnswer() {
        return switch (this) {
            case TheCaptainsToDo(_, StepStanding before) -> before;
            case PutOff(_, StepStanding before) -> before;
            case Waiting _, FailedItsCheck _, NotChecked _, PutBack _, WordGiven _, TickedByTheCaptain _, TickedOnACheck _, TickedOnAFact _, Replaced _ -> this;
        };
    }

    static StepStanding tickedOn(StepEvidence evidence) {
        return switch (evidence) {
            case StepCheck check -> after(check);
            case MetFact met -> new TickedOnAFact(met);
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

    record TickedOnAFact(MetFact met) implements StepStanding {
    }

    record FailedItsCheck(StepCheck check) implements StepStanding {
    }

    record NotChecked(String because, Instant at) implements StepStanding {
    }

    record PutBack(StepEvidence evidence) implements StepStanding {
    }

    record WordGiven(Instant at) implements StepStanding {
    }

    record TheCaptainsToDo(Instant at, StepStanding before) implements StepStanding {
    }

    record PutOff(Instant at, StepStanding before) implements StepStanding {
    }

    record Replaced(StepStanding before) implements StepStanding {

        static Replaced after(StepStanding standing) {
            return standing instanceof Replaced replaced ? replaced : new Replaced(standing);
        }
    }
}
