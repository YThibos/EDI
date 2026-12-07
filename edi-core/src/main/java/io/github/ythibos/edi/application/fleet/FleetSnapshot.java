package io.github.ythibos.edi.application.fleet;

import static java.util.function.Predicate.not;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

public record FleetSnapshot(WaitingOnTheCaptain waiting, DealtWith dealtWith, List<OngoingTask> ongoing, List<ChangingRequest> changing,
        List<FinishingTask> finishing, List<ParkedTask> parked, List<Task> queued, List<LandedTask> landed) {

    public FleetSnapshot {
        ongoing = List.copyOf(ongoing);
        changing = List.copyOf(changing);
        finishing = List.copyOf(finishing);
        parked = List.copyOf(parked);
        queued = List.copyOf(queued);
        landed = List.copyOf(landed);
    }

    public boolean isQuiet() {
        return waiting.isEmpty() && ongoing.isEmpty() && finishing.isEmpty();
    }

    public List<OngoingTask> running() {
        return ongoing.stream().filter(not(this::isStoppedOnAnError)).toList();
    }

    public Optional<ChangingRequest> comingBackOf(TaskId task) {
        return ChangingRequest.comingBackOf(task, changing);
    }

    public Optional<String> whyChanging(OngoingTask ongoing) {
        return ongoing.whyChanging(changing);
    }

    private boolean isStoppedOnAnError(OngoingTask candidate) {
        return waiting.errorStopped().stream().anyMatch(stopped -> stopped.task().id().equals(candidate.task().id()));
    }
}
