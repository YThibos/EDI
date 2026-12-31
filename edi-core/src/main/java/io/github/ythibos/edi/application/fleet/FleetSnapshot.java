package io.github.ythibos.edi.application.fleet;

import static java.util.function.Predicate.not;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.plan.SliceStanding;
import io.github.ythibos.edi.domain.task.Holds;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.update.UpdateWorth;

public record FleetSnapshot(WaitingOnTheCaptain waiting, List<OngoingTask> ongoing, List<ChangingRequest> changing,
        List<FinishingTask> finishing, List<ParkedTask> parked, List<Task> queued, List<LandedTask> landed, List<PlanStandings> plans, Instant takenAt,
        Map<TaskId, Instant> lastMoves, int stepsCheckedForTheCaptain, UpdateWorth update) {

    public FleetSnapshot {
        ongoing = List.copyOf(ongoing);
        changing = List.copyOf(changing);
        finishing = List.copyOf(finishing);
        parked = List.copyOf(parked);
        queued = List.copyOf(queued);
        landed = List.copyOf(landed);
        plans = List.copyOf(plans);
        Objects.requireNonNull(takenAt, "A fleet snapshot is taken at a moment.");
        lastMoves = Map.copyOf(lastMoves);
        Objects.requireNonNull(update, "A fleet snapshot says whether an update is worth it, if only that none is.");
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

    public List<OngoingTask> atWork() {
        return ongoingOutsideThePlans().stream().filter(OngoingTask::isAtWork).toList();
    }

    public List<PlanStandings> plansAtWork() {
        return plans.stream().filter(this::isAtWork).toList();
    }

    public List<OngoingTask> ongoingStandingStill() {
        return ongoingOutsideThePlans().stream().filter(not(OngoingTask::isAtWork)).toList();
    }

    public List<FinishingTask> finishingStandingStill() {
        return finishing.stream().filter(not(FinishingTask::isReportReady)).toList();
    }

    public List<PlanStandings> plansStandingStill() {
        return plans.stream().filter(not(this::isAtWork)).toList();
    }

    public List<FinishingTask> researchDone() {
        return finishing.stream().filter(FinishingTask::isReportReady).filter(scout -> !waiting.holdsSomethingOpenOf(scout.task().id())).toList();
    }

    public List<ParkedTask> waitingOnOthers() {
        return parked.stream().filter(ParkedTask::waitsOnSomeoneOutside).toList();
    }

    public List<ParkedTask> heldOnOurSide() {
        return parked.stream().filter(not(ParkedTask::waitsOnSomeoneOutside)).toList();
    }

    public boolean isAtWork(PlanStandings standings) {
        return standings.plan().tasks().stream().anyMatch(this::isAtWork);
    }

    public boolean isAtWork(TaskId task) {
        return ongoingOf(task).filter(OngoingTask::isAtWork).isPresent();
    }

    public List<Integer> runningSlicesOf(PlanStandings standings) {
        return standings.slices().stream()
                .filter(SliceStanding::isWorking)
                .filter(standing -> isAtWork(standing.task().id()))
                .filter(standing -> !isStoppedOnAnError(standing.task().id()))
                .map(standing -> standing.slice().number())
                .toList();
    }

    public WaitsOn waitsOn(OngoingTask standing) {
        Instant since = lastMoveOf(standing.task());
        return standing.isAtWork() ? WaitsOn.aWorker(since) : WaitsOn.nobody(since);
    }

    public WaitsOn waitsOn(FinishingTask finishing) {
        Instant since = lastMoveOf(finishing.task());
        return finishing.isReportReady() ? WaitsOn.theCaptain(since) : WaitsOn.nobody(since);
    }

    public WaitsOn waitsOn(ParkedTask parked) {
        return parked.outsideWait()
                .map(outside -> WaitsOn.someoneOutside(outside.party(), outside.since()))
                .orElseGet(() -> WaitsOn.theCaptain(parked.heldSince()));
    }

    public WaitsOn waitsOn(PlanStandings standings) {
        Instant since = lastMoveOf(standings);
        if (isAtWork(standings)) {
            return WaitsOn.aWorker(since);
        }
        return standings.nextSlice().flatMap(next -> waitsOnToStart(next, standings)).orElseGet(() -> WaitsOn.nobody(since));
    }

    public WaitsOn waitsOnAsQueued(Task task) {
        return WaitsOn.aWorker(task.created());
    }

    public Optional<String> sliceOf(TaskId task) {
        return plans.stream()
                .flatMap(standings -> standings.slices().stream()
                        .filter(standing -> standing.task().id().equals(task))
                        .map(standing -> standings.plan().key() + " slice " + standing.slice().number()))
                .findFirst();
    }

    public boolean isStale(WaitsOn waitsOn) {
        return waitsOn.isStaleAt(takenAt);
    }

    private Instant lastMoveOf(Task task) {
        return lastMoves.getOrDefault(task.id(), Optional.ofNullable(task.closed()).orElse(task.created()));
    }

    private Instant lastMoveOf(PlanStandings standings) {
        return standings.slices().stream().map(standing -> lastMoveOf(standing.task())).max(Comparator.naturalOrder()).orElse(takenAt);
    }

    private Optional<WaitsOn> waitsOnToStart(SliceStanding next, PlanStandings standings) {
        if (standings.canStart(next)) {
            return Optional.of(waitsOnAsQueued(next.task()));
        }
        return waitsOnWhileHeld(next.task().holds()).or(() -> standings.awaitedBy(next).flatMap(this::waitsOnTheCaptainFor));
    }

    private static Optional<WaitsOn> waitsOnWhileHeld(Holds holds) {
        return holds.outsideWait()
                .map(outside -> WaitsOn.someoneOutside(outside.party(), outside.since()))
                .or(() -> holds.onTheCaptainSince().map(WaitsOn::theCaptain));
    }

    private Optional<WaitsOn> waitsOnTheCaptainFor(SliceStanding awaited) {
        Task task = awaited.task();
        return waiting.isBeforeTheCaptain(task.id()) ? Optional.of(WaitsOn.theCaptain(lastMoveOf(task))) : Optional.empty();
    }

    private Set<TaskId> slicesOfThePlans() {
        return plans.stream().flatMap(standings -> standings.plan().tasks().stream()).collect(Collectors.toSet());
    }
}
