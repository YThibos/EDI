package io.github.ythibos.edi.application.task;

import java.util.List;

import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.TaskCost;
import io.github.ythibos.edi.domain.event.RecordedEvent;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.Wait;
import io.github.ythibos.edi.domain.task.WorkedTime;
import io.github.ythibos.edi.domain.validation.RunOfRecord;

public record TaskDetail(
        Task task,
        List<Wait> waits,
        List<Decision> decisions,
        Delivery delivery,
        RunOfRecord runOfRecord,
        TaskCost cost,
        WorkedTime worked,
        List<StageReached> stages,
        List<RecordedEvent> timeline) {

    public TaskDetail {
        waits = List.copyOf(waits);
        decisions = List.copyOf(decisions);
        stages = List.copyOf(stages);
        timeline = List.copyOf(timeline);
    }
}
