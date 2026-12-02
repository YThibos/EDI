package io.github.ythibos.edi.application.fleet;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.PipelineRun;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

public record ChangingRequest(Task task, Delivery delivery, String whatMovedIt, PipelineRun latestRun, List<Integer> unacknowledgedSteers) {

    public ChangingRequest {
        unacknowledgedSteers = List.copyOf(unacknowledgedSteers);
    }

    public static Optional<ChangingRequest> comingBackOf(TaskId task, List<ChangingRequest> changing) {
        return changing.stream().filter(request -> request.task().id().equals(task)).findFirst();
    }

    public boolean wasMarkedReady() {
        return !delivery.draft();
    }

    public String whyChanging() {
        return Stream.of(Optional.ofNullable(whatMovedIt), stillADraft(), pipelineStillChanging(), checksFailing(), textRefused(), steersStillWaiting())
                .flatMap(Optional::stream)
                .collect(Collectors.joining("; "));
    }

    private Optional<String> stillADraft() {
        return delivery.draft() ? Optional.of("still a draft") : Optional.empty();
    }

    private Optional<String> pipelineStillChanging() {
        return Optional.ofNullable(latestRun).filter(run -> run.stillChanges(delivery)).map(ChangingRequest::whatThePipelineDoes);
    }

    private static String whatThePipelineDoes(PipelineRun run) {
        if (!run.isRunning()) {
            return "its pipeline failed in its " + run.step() + " step";
        }
        if (run.awaitsGreenChecks()) {
            return "its checks are not green yet";
        }
        return run.step() == null ? "its pipeline is still at work" : "its pipeline is still at work in its " + run.step() + " step";
    }

    private Optional<String> checksFailing() {
        return delivery.checksFailed() ? Optional.of("checks failing on its head") : Optional.empty();
    }

    private Optional<String> textRefused() {
        return delivery.textRefused() ? Optional.of("its text refused by the publish check") : Optional.empty();
    }

    private Optional<String> steersStillWaiting() {
        if (unacknowledgedSteers.isEmpty()) {
            return Optional.empty();
        }
        String numbers = unacknowledgedSteers.stream().map(String::valueOf).collect(Collectors.joining(", "));
        return Optional.of((unacknowledgedSteers.size() == 1 ? "steer " : "steers ") + numbers + " not acknowledged");
    }
}
