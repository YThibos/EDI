package io.github.ythibos.edi.application.fleet;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.task.Hold;
import io.github.ythibos.edi.domain.task.HoldKind;
import io.github.ythibos.edi.domain.task.HoldUntil;
import io.github.ythibos.edi.domain.task.Task;

public record ParkedTask(Task task, Decision decision, List<Task> blockers) {

    public ParkedTask {
        blockers = List.copyOf(blockers);
    }

    public Optional<Hold.OutsideWait> outsideWait() {
        return task.holds().ofKind(HoldKind.OUTSIDE).map(Hold.OutsideWait.class::cast);
    }

    public boolean waitsOnSomeoneOutside() {
        return outsideWait().isPresent();
    }

    public Instant heldSince() {
        return task.holds().held().stream().map(Hold::since).min(Comparator.naturalOrder()).orElse(task.created());
    }

    public boolean isBlocked() {
        return !blockers.isEmpty();
    }

    public String whyParked() {
        if (isBlocked()) {
            return "blocked by " + blockers.stream().map(blocker -> blocker.intake().title()).collect(Collectors.joining(", "));
        }
        if (waitsOnSomeoneOutside()) {
            return outsideWait().orElseThrow().reason();
        }
        return switch (task.holds().releasable().getFirst().until()) {
            case HoldUntil.Day day -> "deferred until " + day.date();
            case HoldUntil.CaptainsWord _ -> "on hold";
        };
    }
}
