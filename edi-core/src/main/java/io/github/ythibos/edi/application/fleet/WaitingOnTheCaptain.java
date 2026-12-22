package io.github.ythibos.edi.application.fleet;

import java.util.List;
import java.util.stream.Stream;

public record WaitingOnTheCaptain(List<OpenDecision> decisions, List<WaitingBoard> boards, List<ReadyForReview> reviews,
        List<WorkerQuestion> workerQuestions, List<MergedDeliveryWaiting> mergedDeliveries, List<TicketWaiting> tickets, List<TicketWaiting> quietTickets,
        List<ErrorStoppedWorker> errorStopped) {

    public WaitingOnTheCaptain {
        decisions = List.copyOf(decisions);
        boards = List.copyOf(boards);
        reviews = List.copyOf(reviews);
        workerQuestions = List.copyOf(workerQuestions);
        mergedDeliveries = List.copyOf(mergedDeliveries);
        tickets = List.copyOf(tickets);
        quietTickets = List.copyOf(quietTickets);
        errorStopped = List.copyOf(errorStopped);
    }

    public List<StepAfterLandingWaiting> stepsAfterLanding() {
        return Stream.concat(mergedDeliveries.stream().flatMap(merged -> merged.openSteps().stream()),
                tickets.stream().flatMap(ticket -> ticket.openSteps().stream())).toList();
    }

    public int count() {
        return decisions.size() + boards.size() + reviews.size() + stepsAfterLanding().size();
    }

    public boolean isEmpty() {
        return count() == 0;
    }
}
