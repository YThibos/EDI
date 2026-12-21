package io.github.ythibos.edi.domain.plan;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.Wait;

public record SliceStanding(Slice slice, Task task, List<Wait> waits, boolean dispatched) {

    public SliceStanding {
        waits = List.copyOf(waits);
    }

    public boolean isEligible() {
        return task.stage() == TaskStage.QUEUED && !task.isHeld() && waits.stream().allMatch(Wait::isMet);
    }

    public boolean takesAPlace() {
        return task.stage().isOngoing() || dispatched && task.stage() == TaskStage.QUEUED && !isEligible();
    }

    public String stageWord() {
        return hasLanded() ? TaskStage.LANDED.word() : task.stage().word();
    }

    public boolean isWorking() {
        return task.stage().isOngoing();
    }

    public boolean isWaitingToStart() {
        return task.stage() == TaskStage.QUEUED;
    }

    public boolean hasStarted() {
        return !isWaitingToStart() && task.stage() != TaskStage.DROPPED;
    }

    public boolean hasLanded() {
        return task.stage().hasLanded();
    }

    public boolean isUnfinished() {
        return !hasLanded() && task.stage() != TaskStage.DROPPED;
    }

    public List<Wait> unmetWaitsOutside(Plan plan) {
        Optional<TaskId> awaitedInThePlan = plan.taskAwaitedBy(slice);
        return Wait.unmet(waits).stream().filter(wait -> !isOn(awaitedInThePlan, wait)).toList();
    }

    private static boolean isOn(Optional<TaskId> task, Wait wait) {
        return task.filter(wait.task()::equals).isPresent();
    }
}
