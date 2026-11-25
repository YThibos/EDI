package io.github.ythibos.edi.application.worker;

import java.time.Instant;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.StageTrigger.Change;
import io.github.ythibos.edi.domain.task.StageTrigger.DoneReported;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public class HandoverStages {

    private final TaskStore tasks;
    private final TaskStages stages;

    public HandoverStages(TaskStore tasks, TaskStages stages) {
        this.tasks = tasks;
        this.stages = stages;
    }

    public void delivered(WorkerId worker, DoneReported done, Actor actor, Instant at) {
        Task task = tasks.get(worker.task());
        if (task.stage().isOngoing()) {
            stages.moved(task, done, actor, at);
        }
    }

    public void backAtWork(WorkerId worker, Actor actor, Instant at) {
        changed(worker.task(), ChangeCause.WORKER_WORKING, actor, at);
    }

    public void changed(TaskId id, ChangeCause cause, Actor actor, Instant at) {
        Task task = tasks.get(id);
        if (task.stage().isHandedOver()) {
            stages.moved(task, new Change(cause), actor, at);
        }
    }
}
