package io.github.ythibos.edi.domain.ticket;

import java.util.Comparator;
import java.util.List;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepStanding;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;

public record StepsOfATicket(Ticket ticket, List<StepsOfALanding> landings) {

    public StepsOfATicket {
        landings = landings.stream().filter(landing -> ticket.holds(landing.task()))
                .sorted(Comparator.comparingInt(landing -> ticket.orderOf(landing.task())))
                .toList();
    }

    public CallKey call() {
        return ticket.call();
    }

    public List<StepAfterLanding> inOrderOfKind() {
        return landings.stream().flatMap(landing -> landing.stepsOfTheCaptain().stream()).sorted(Comparator.comparing(step -> step.written().kind())).toList();
    }

    public List<StepAfterLanding> open() {
        return landings.stream().flatMap(landing -> landing.openForTheCaptain().stream()).toList();
    }

    public StepStanding standingOf(StepAfterLanding step) {
        return landings.stream().filter(landing -> landing.task().equals(step.task())).findFirst().orElseThrow().standingOf(step);
    }

    public boolean listsAStepOfTheCaptain() {
        return landings.stream().anyMatch(StepsOfALanding::listsAStepOfTheCaptain);
    }

    public boolean waitsOnTheCaptain() {
        return !open().isEmpty();
    }

    public boolean waitsOnASlice() {
        return listsAStepOfTheCaptain() && !waitsOnTheCaptain() && !ticket.stillToBeMerged().isEmpty();
    }
}
