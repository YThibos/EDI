package io.github.ythibos.edi.domain.ticket;

import java.util.List;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

public record Ticket(WorkKey key, List<Task> slices, List<Task> shipsOfEndedRounds) {

    public Ticket {
        slices = List.copyOf(slices);
        shipsOfEndedRounds = List.copyOf(shipsOfEndedRounds);
    }

    public CallKey call() {
        return new CallKey.OfATicket(key);
    }

    public List<Task> stillToBeMerged() {
        return slices.stream().filter(slice -> slice.stage().isStillToBeMerged()).toList();
    }

    public List<Task> atWork() {
        return slices.stream().filter(slice -> slice.stage().isMergeable()).toList();
    }

    public boolean gathersSeveralSlices() {
        return slices.size() > 1;
    }

    public boolean holds(TaskId task) {
        return slices.stream().anyMatch(slice -> slice.id().equals(task));
    }

    public List<Task> shipsOfEveryRound() {
        return Stream.concat(shipsOfEndedRounds.stream(), slices.stream()).toList();
    }

    public int orderOf(TaskId task) {
        return slices.stream().map(Task::id).toList().indexOf(task);
    }

    public static String nameOf(Task slice) {
        return slice.intake().titleAfterItsKey();
    }
}
