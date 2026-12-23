package io.github.ythibos.edi.application.task;

import java.time.Instant;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskHeld;
import io.github.ythibos.edi.domain.task.Hold;
import io.github.ythibos.edi.domain.task.HoldKind;
import io.github.ythibos.edi.domain.task.HoldUntil;
import io.github.ythibos.edi.domain.task.Task;

@Service
public class HoldTask {

    private final TaskStore tasks;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public HoldTask(TaskStore tasks, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Task hold(TaskReference reference, HoldKind kind, String reason, HoldUntil until, Actor actor) {
        return held(reference, now -> Hold.setByTheCaptain(kind, reason, until, now), actor);
    }

    public Task holdOnSomeoneOutside(TaskReference reference, String party, String reason, Actor actor) {
        return held(reference, now -> Hold.outside(party, reason, now), actor);
    }

    private Task held(TaskReference reference, Function<Instant, Hold> holdSetAt, Actor actor) {
        return transaction.execute(_ -> {
            Instant now = clock.now();
            Hold hold = holdSetAt.apply(now);
            Task held = tasks.get(reference).held(hold);
            tasks.update(held);
            events.record(new TaskHeld(held.id(), hold), actor, now);
            return held;
        });
    }
}
