package io.github.ythibos.edi.domain.ticket;

import java.time.Instant;
import java.util.Map;
import java.util.function.BiPredicate;

import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

public record SliceMoments(Map<TaskId, Instant> keyings, BiPredicate<Task, Instant> completeness) {

    public SliceMoments {
        keyings = Map.copyOf(keyings);
    }

    public Instant joinedItsKey(Task ship) {
        return keyings.getOrDefault(ship.id(), ship.created());
    }

    public boolean wasCompleteBefore(Task ship, Instant moment) {
        return completeness.test(ship, moment);
    }
}
