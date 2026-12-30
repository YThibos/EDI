package io.github.ythibos.edi.application.fleet;

import static java.util.function.Predicate.not;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.validation.RunOfRecord;
import io.github.ythibos.edi.domain.worker.Worker;

public record OngoingTask(Task task, Worker worker, RunOfRecord runOfRecord, Delivery delivery, String whatMovedIt) {

    public boolean isAtWork() {
        return hasAWorkerAtWork() || hasItsRunOfRecordRunning();
    }

    private boolean hasAWorkerAtWork() {
        return worker != null && worker.isAtWork();
    }

    private boolean hasItsRunOfRecordRunning() {
        return runOfRecord != null && runOfRecord.isRunning();
    }

    public Optional<Delivery> stackedRequest() {
        return Optional.ofNullable(delivery).filter(Delivery::isStacked).filter(not(Delivery::isClosed));
    }

    public Optional<String> whyChanging(List<ChangingRequest> changing) {
        return ChangingRequest.comingBackOf(task.id(), changing).map(ChangingRequest::whyChanging).or(() -> Optional.ofNullable(whatMovedIt));
    }
}
