package io.github.ythibos.edi.domain.ticket;

import java.util.List;

import io.github.ythibos.edi.domain.delivery.OpenAsk;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;

public record BoxesOfSteps(List<StepsOfALanding> deliveries, List<StepsOfATicket> tickets, List<StepsOfATicket> quietTickets) {

    public BoxesOfSteps {
        deliveries = List.copyOf(deliveries);
        tickets = List.copyOf(tickets);
        quietTickets = List.copyOf(quietTickets);
    }

    public static BoxesOfSteps of(List<StepsOfALanding> landings, List<Ticket> tickets) {
        List<StepsOfATicket> gathered = ticketsOfSeveralSlices(landings, tickets);
        return new BoxesOfSteps(deliveriesOutside(gathered, landings),
                gathered.stream().map(StepsOfATicket::onTheList).filter(StepsOfATicket::waitsOnTheCaptain).toList(),
                gathered.stream().filter(StepsOfATicket::waitsOnASlice).filter(ticket -> ticket.walkThroughWaits() || !asksForHisWord(ticket, landings))
                        .map(StepsOfATicket::quietly).toList());
    }

    private static boolean asksForHisWord(StepsOfATicket ticket, List<StepsOfALanding> landings) {
        return landings.stream().filter(landing -> ticket.ticket().holds(landing.task())).flatMap(landing -> landing.openAsks().stream()).anyMatch(OpenAsk::isOnTheList);
    }

    private static List<StepsOfATicket> ticketsOfSeveralSlices(List<StepsOfALanding> landings, List<Ticket> tickets) {
        return tickets.stream().filter(Ticket::gathersSeveralSlices).map(ticket -> new StepsOfATicket(ticket, landings))
                .filter(StepsOfATicket::listsAStepOfTheCaptain)
                .toList();
    }

    private static List<StepsOfALanding> deliveriesOutside(List<StepsOfATicket> gathered, List<StepsOfALanding> landings) {
        return landings.stream().map(StepsOfALanding::withoutItsAsks).filter(StepsOfALanding::waitsOnTheCaptain)
                .filter(landing -> gathered.stream().noneMatch(ticket -> ticket.ticket().holds(landing.task())))
                .toList();
    }
}
