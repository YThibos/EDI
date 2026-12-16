package io.github.ythibos.edi.application.task;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskRetitled;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TitleVocabulary;

@Service
public class RetitleTask {

    private final TaskStore tasks;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RetitleTask(TaskStore tasks, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Task retitle(TaskReference reference, String title, Actor actor) {
        TitleVocabulary.requirePlain(title);
        return transaction.execute(_ -> recorded(reference, title, actor));
    }


    private Task recorded(TaskReference reference, String title, Actor actor) {
        Task retitled = tasks.get(reference).retitled(title);
        tasks.update(retitled);
        events.record(new TaskRetitled(retitled.id(), retitled.intake().title()), actor, clock.now());
        return retitled;
    }
}
