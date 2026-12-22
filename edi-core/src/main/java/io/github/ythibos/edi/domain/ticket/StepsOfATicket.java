package io.github.ythibos.edi.domain.ticket;

import java.util.Comparator;
import java.util.List;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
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
        return landings.stream().flatMap(landing -> landing.steps().stream()).sorted(Comparator.comparing(step -> step.written().kind())).toList();
    }

    public List<StepAfterLanding> open() {
        return landings.stream().flatMap(landing -> landing.open().stream()).toList();
    }

    public boolean isClosed(StepAfterLanding step) {
        return landings.stream().filter(landing -> landing.task().equals(step.task())).anyMatch(landing -> landing.isClosed(step));
    }

    public boolean listsAnyStep() {
        return landings.stream().anyMatch(StepsOfALanding::listsAnyStep);
    }

    public boolean waitsOnTheCaptain() {
        return !open().isEmpty();
    }

    public boolean waitsOnASlice() {
        return listsAnyStep() && !waitsOnTheCaptain() && !ticket.stillToBeMerged().isEmpty();
    }
}
