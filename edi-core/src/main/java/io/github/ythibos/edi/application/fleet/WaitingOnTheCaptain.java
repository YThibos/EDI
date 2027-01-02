package io.github.ythibos.edi.application.fleet;

import java.util.List;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.task.TaskId;

public record WaitingOnTheCaptain(List<OpenDecision> decisions, List<WaitingBoard> boards, List<ReadyForReview> reviews,
        List<WorkerQuestion> workerQuestions, List<MergedDeliveryWaiting> mergedDeliveries, List<TicketWaiting> tickets, List<TicketWaiting> quietTickets,
        List<AskWaiting> asks, List<ErrorStoppedWorker> errorStopped) {

    public WaitingOnTheCaptain {
        decisions = List.copyOf(decisions);
        boards = List.copyOf(boards);
        reviews = List.copyOf(reviews);
        workerQuestions = List.copyOf(workerQuestions);
        mergedDeliveries = List.copyOf(mergedDeliveries);
        tickets = List.copyOf(tickets);
        quietTickets = List.copyOf(quietTickets);
        asks = List.copyOf(asks);
        errorStopped = List.copyOf(errorStopped);
    }

    public List<BoxOfStepsWaiting> boxesOfSteps() {
        return Stream.concat(mergedDeliveries.stream().map(MergedDeliveryWaiting::box), tickets.stream().map(TicketWaiting::box)).toList();
    }

    public List<AskWaiting> asksOnTheList() {
        return asks.stream().filter(waiting -> waiting.ask().isOnTheList()).toList();
    }

    public List<AskWaiting> asksPutOff() {
        return asks.stream().filter(waiting -> waiting.ask().isPutOff()).toList();
    }

    public boolean holdsSomethingOpenOf(TaskId task) {
        return decisions.stream().anyMatch(open -> open.task().id().equals(task)) || boards.stream().anyMatch(board -> board.task().id().equals(task));
    }

    public boolean isBeforeTheCaptain(TaskId task) {
        return holdsSomethingOpenOf(task) || reviews.stream().anyMatch(review -> review.task().id().equals(task));
    }

    public int count() {
        return decisions.size() + boards.size() + reviews.size() + boxesOfSteps().size() + asksOnTheList().size();
    }

    public boolean isEmpty() {
        return count() == 0;
    }
}
