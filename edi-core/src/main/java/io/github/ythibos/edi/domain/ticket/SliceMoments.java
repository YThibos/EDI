package io.github.ythibos.edi.domain.ticket;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

public record SliceMoments(Map<TaskId, Instant> keyings, Function<Task, Optional<Instant>> completions) {

    public SliceMoments {
        keyings = Map.copyOf(keyings);
    }

    public Instant joinedItsKey(Task ship) {
        return keyings.getOrDefault(ship.id(), ship.created());
    }

    public Optional<Instant> completed(Task ship) {
        return completions.apply(ship);
    }
}
