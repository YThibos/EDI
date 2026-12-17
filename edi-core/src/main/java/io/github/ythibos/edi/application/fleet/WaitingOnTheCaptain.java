package io.github.ythibos.edi.application.fleet;

import java.util.List;

public record WaitingOnTheCaptain(List<OpenDecision> decisions, List<WaitingBoard> boards, List<ReadyForReview> reviews,
        List<WorkerQuestion> workerQuestions, List<MergedDeliveryWaiting> mergedDeliveries) {

    public WaitingOnTheCaptain {
        decisions = List.copyOf(decisions);
        boards = List.copyOf(boards);
        reviews = List.copyOf(reviews);
        workerQuestions = List.copyOf(workerQuestions);
        mergedDeliveries = List.copyOf(mergedDeliveries);
    }

    public List<StepAfterLandingWaiting> stepsAfterLanding() {
        return mergedDeliveries.stream().flatMap(merged -> merged.openSteps().stream()).toList();
    }

    public int count() {
        return decisions.size() + boards.size() + reviews.size() + stepsAfterLanding().size();
    }

    public boolean isEmpty() {
        return count() == 0;
    }
}
