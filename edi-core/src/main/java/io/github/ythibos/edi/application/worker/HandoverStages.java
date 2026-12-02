package io.github.ythibos.edi.application.worker;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.delivery.DoneClaims.ClaimedDone;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.StageTrigger.Change;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public class HandoverStages {

    private final TaskStore tasks;
    private final InboxStore inbox;
    private final DeliveryStore deliveries;
    private final TaskStages stages;

    public HandoverStages(TaskStore tasks, InboxStore inbox, DeliveryStore deliveries, TaskStages stages) {
        this.tasks = tasks;
        this.inbox = inbox;
        this.deliveries = deliveries;
        this.stages = stages;
    }

    public void delivered(WorkerId worker, ClaimedDone claimed, Actor actor, Instant at) {
        Task task = tasks.get(worker.task());
        if (task.stage().isOngoing()) {
            stages.moved(task, claimed.done().withMessagesWaiting(messagesWaitingFor(task.id())), actor, at);
        }
        if (task.stage().isOngoing() || task.stage().isHandedOver()) {
            claimed.request().ifPresent(request -> deliveries.saveDeliveredHead(task.id(), request.headCommit()));
        }
    }

    public void reportedAfterItsDone(WorkerId worker, StatusState state, Actor actor, Instant at) {
        changed(worker.task(), ChangeCause.ofItsWorkerReporting(state), actor, at);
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
