package io.github.ythibos.edi.application.worker;

import java.util.List;

import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.validation.RunOfRecord;
import io.github.ythibos.edi.domain.worker.Worker;

public record WorkerDetail(Worker worker, List<InboxMessage> steers, RunOfRecord runOfRecord) {

    public WorkerDetail {
        steers = List.copyOf(steers);
    }
}
