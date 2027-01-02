package io.github.ythibos.edi.testing;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.application.delivery.DoneClaims.ClaimedDone;
import io.github.ythibos.edi.domain.delivery.AccountedCriteria;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.StageTrigger.DoneReported;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.WorkerId;

public final class Handovers {

    private static final ClaimedDone A_CLEAN_DONE = new ClaimedDone(new DoneReported(List.of(), List.of(), List.of(), Optional.empty(), List.of(), true),
            Optional.empty(), AccountedCriteria.NONE);

    private Handovers() {
    }

    public static void delivered(TestHome home, WorkerId worker) {
        home.handoverStages().delivered(worker, A_CLEAN_DONE, Actor.worker(worker), home.clock().now());
        home.deliveries().of(worker.task()).ifPresent(request -> home.deliveries().saveDeliveredHead(worker.task(), request.headCommit()));
        observedOnTheForge(home, worker.task());
    }

    public static void observedOnTheForge(TestHome home, TaskId task) {
        home.requestStages().observed(task);
    }
}
