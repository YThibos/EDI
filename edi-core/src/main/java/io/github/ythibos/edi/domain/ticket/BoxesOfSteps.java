package io.github.ythibos.edi.domain.ticket;

import java.util.List;

import io.github.ythibos.edi.domain.delivery.StepsOfALanding;

public record BoxesOfSteps(List<StepsOfALanding> deliveries, List<StepsOfATicket> tickets, List<StepsOfATicket> quietTickets) {

    public BoxesOfSteps {
        deliveries = List.copyOf(deliveries);
        tickets = List.copyOf(tickets);
        quietTickets = List.copyOf(quietTickets);
    }

    public static BoxesOfSteps of(List<StepsOfALanding> landings, List<Ticket> tickets) {
        List<StepsOfATicket> gathered = ticketsOfSeveralDeliveries(landings, tickets);
        return new BoxesOfSteps(deliveriesOutside(gathered, landings),
                gathered.stream().filter(StepsOfATicket::waitsOnTheCaptain).toList(),
                gathered.stream().filter(StepsOfATicket::waitsOnASlice).toList());
    }

    private static List<StepsOfATicket> ticketsOfSeveralDeliveries(List<StepsOfALanding> landings, List<Ticket> tickets) {
        return tickets.stream().filter(Ticket::gathersSeveralDeliveries).map(ticket -> new StepsOfATicket(ticket, landings))
                .filter(StepsOfATicket::listsAnyStep)
                .toList();
    }

    private static List<StepsOfALanding> deliveriesOutside(List<StepsOfATicket> gathered, List<StepsOfALanding> landings) {
        return landings.stream().filter(StepsOfALanding::waitsOnTheCaptain)
                .filter(landing -> gathered.stream().noneMatch(ticket -> ticket.ticket().holds(landing.task())))
                .toList();
    }
}
