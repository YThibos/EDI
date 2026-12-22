package io.github.ythibos.edi.application.worker;

import java.util.Optional;

import io.github.ythibos.edi.domain.worker.WorkerAccount;
import io.github.ythibos.edi.domain.worker.WorkerAccountState;

public record WorkerUserReport(String owner, Optional<NamedAccount> account) {

    public static WorkerUserReport unnamed(String owner) {
        return new WorkerUserReport(owner, Optional.empty());
    }

    public static WorkerUserReport named(String owner, WorkerAccount account, WorkerAccountState state) {
        return new WorkerUserReport(owner, Optional.of(new NamedAccount(account, state)));
    }

    public record NamedAccount(WorkerAccount account, WorkerAccountState state) {
    }
}
