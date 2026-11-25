package io.github.ythibos.edi.application.worker;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.StageTrigger.Change;
import io.github.ythibos.edi.domain.task.StageTrigger.DoneReported;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public class HandoverStages {

    private final TaskStore tasks;
    private final InboxStore inbox;
    private final TaskStages stages;

    public HandoverStages(TaskStore tasks, InboxStore inbox, TaskStages stages) {
        this.tasks = tasks;
        this.inbox = inbox;
        this.stages = stages;
    }

    public void delivered(WorkerId worker, DoneReported done, Actor actor, Instant at) {
        Task task = tasks.get(worker.task());
        if (task.stage().isOngoing()) {
            stages.moved(task, done.withMessagesWaiting(messagesWaitingFor(task.id())), actor, at);
        }
    }

    public void backAtWork(WorkerId worker, Actor actor, Instant at) {
        changed(worker.task(), ChangeCause.WORKER_WORKING, actor, at);
    }

    public boolean changed(TaskId id, ChangeCause cause, Actor actor, Instant at) {
        Task task = tasks.get(id);
        if (!task.stage().isHandedOver()) {
            return false;
        }
        stages.moved(task, new Change(cause), actor, at);
        return true;
    }

    private List<Integer> messagesWaitingFor(TaskId task) {
        return inbox.unacknowledgedOf(task).stream().map(InboxMessage::number).toList();
    }
}
