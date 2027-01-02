package io.github.ythibos.edi.application.task;

import static java.util.function.Predicate.not;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.ItemReading;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ItemRead;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class RecordItemReading {

    private final TaskStore tasks;
    private final DecisionStore decisions;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RecordItemReading(TaskStore tasks, DecisionStore decisions, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.decisions = decisions;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public TaskId record(TaskReference reference, ItemReading reading, Actor actor) {
        return transaction.execute(_ -> {
            Task ship = tasks.get(reference);
            ship.requireAShipNotYetDispatched();
            reading.requireAnsweredAmong(answeredDecisionsOf(ship.id()), ship.id());
            events.record(new ItemRead(ship.id(), reading), actor, clock.now());
            return ship.id();
        });
    }

    private List<DecisionNumber> answeredDecisionsOf(TaskId task) {
        return decisions.everyOneOfTask(task).stream().filter(not(Decision::isOpen)).map(Decision::number).toList();
    }
}
