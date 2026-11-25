package io.github.ythibos.edi.testing;

import java.util.List;

import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.StageTrigger.DoneReported;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.WorkerId;

public final class Handovers {

    private static final DoneReported A_CLEAN_DONE = new DoneReported(List.of(), List.of(), List.of(), false, List.of(), true);

    private Handovers() {
    }

    public static void delivered(TestHome home, WorkerId worker) {
        home.handoverStages().delivered(worker, A_CLEAN_DONE, Actor.worker(worker), home.clock().now());
        home.deliveries().of(worker.task()).ifPresent(request -> home.deliveries().save(request.deliveredAt(request.headCommit())));
        observedOnTheForge(home, worker.task());
    }

    public static void observedOnTheForge(TestHome home, TaskId task) {
        home.deliveries().of(task).ifPresent(home.requestStages()::observed);
    }
}
