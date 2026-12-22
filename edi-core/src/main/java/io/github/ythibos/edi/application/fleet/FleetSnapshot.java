package io.github.ythibos.edi.application.fleet;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

public record FleetSnapshot(WaitingOnTheCaptain waiting, DealtWith dealtWith, List<OngoingTask> ongoing, List<ChangingRequest> changing,
        List<FinishingTask> finishing, List<ParkedTask> parked, List<Task> queued, List<LandedTask> landed, List<PlanStandings> plans) {

    public FleetSnapshot {
        ongoing = List.copyOf(ongoing);
        changing = List.copyOf(changing);
        finishing = List.copyOf(finishing);
        parked = List.copyOf(parked);
        queued = List.copyOf(queued);
        landed = List.copyOf(landed);
        plans = List.copyOf(plans);
    }

    public boolean isQuiet() {
        return waiting.isEmpty() && ongoing.isEmpty() && finishing.isEmpty() && plans.isEmpty();
    }

    public Optional<ChangingRequest> comingBackOf(TaskId task) {
        return ChangingRequest.comingBackOf(task, changing);
    }

    public Optional<String> whyChanging(OngoingTask ongoing) {
        return ongoing.whyChanging(changing);
    }

    public Optional<String> whyChanging(TaskId task) {
        return ongoingOf(task).flatMap(standing -> whyChanging(standing));
    }

    public boolean isOngoing(TaskId task) {
        return ongoingOf(task).isPresent();
    }

    public Optional<OngoingTask> ongoingOf(TaskId task) {
        return ongoing.stream().filter(standing -> standing.task().id().equals(task)).findFirst();
    }

    public boolean isStoppedOnAnError(TaskId task) {
        return errorStopOf(task).isPresent();
    }

    public Optional<Instant> errorStopOf(TaskId task) {
        return waiting.errorStopped().stream().filter(stopped -> stopped.task().id().equals(task)).map(ErrorStoppedWorker::stoppedAt).findFirst();
    }

    public List<OngoingTask> ongoingOutsideThePlans() {
        Set<TaskId> inThePlans = slicesOfThePlans();
        return ongoing.stream().filter(standing -> !inThePlans.contains(standing.task().id())).toList();
    }

    public List<Task> queuedOutsideThePlans() {
        Set<TaskId> inThePlans = slicesOfThePlans();
        return queued.stream().filter(task -> !inThePlans.contains(task.id())).toList();
    }

    public List<OngoingTask> runningOutsideThePlans() {
        return ongoingOutsideThePlans().stream().filter(standing -> !isStoppedOnAnError(standing.task().id())).toList();
    }

    private Set<TaskId> slicesOfThePlans() {
        return plans.stream().flatMap(standings -> standings.plan().tasks().stream()).collect(Collectors.toSet());
    }
}
