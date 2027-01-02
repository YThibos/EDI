package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;
import java.util.Optional;

import io.github.ythibos.edi.domain.delivery.StepStanding.FailedItsCheck;
import io.github.ythibos.edi.domain.delivery.StepStanding.NotChecked;
import io.github.ythibos.edi.domain.delivery.StepStanding.PutBack;
import io.github.ythibos.edi.domain.delivery.StepStanding.PutOff;
import io.github.ythibos.edi.domain.delivery.StepStanding.Replaced;
import io.github.ythibos.edi.domain.delivery.StepStanding.TheCaptainsToDo;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedByTheCaptain;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedOnACheck;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedOnAFact;
import io.github.ythibos.edi.domain.delivery.StepStanding.Waiting;
import io.github.ythibos.edi.domain.delivery.StepStanding.WordGiven;

public record OpenAsk(StepAfterLanding step, StepStanding standing, Optional<String> unreadableFact, Optional<Instant> waitsUnjudgedSince) {

    public AskedAct act() {
        return new AskedAct(step.written());
    }

    public Optional<AnswerToAnAsk> answer() {
        return switch (standing) {
            case WordGiven _ -> Optional.of(AnswerToAnAsk.DO_IT);
            case TheCaptainsToDo _ -> Optional.of(AnswerToAnAsk.MYSELF);
            case PutOff _ -> Optional.of(AnswerToAnAsk.NOT_NOW);
            case Waiting _, FailedItsCheck _, NotChecked _, PutBack _, TickedByTheCaptain _, TickedOnACheck _, TickedOnAFact _, Replaced _ -> Optional.empty();
        };
    }

    public boolean waitsOnTheCaptain() {
        return !isToBeCarriedOut();
    }

    public boolean isOnTheList() {
        return waitsOnTheCaptain() && !isPutOff();
    }

    public boolean isToBeCarriedOut() {
        return isAnswered(AnswerToAnAsk.DO_IT);
    }

    public boolean isPutOff() {
        return isAnswered(AnswerToAnAsk.NOT_NOW);
    }

    private boolean isAnswered(AnswerToAnAsk given) {
        return answer().filter(given::equals).isPresent();
    }
}
