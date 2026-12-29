package io.github.ythibos.edi.application.worker;

import java.util.Optional;

import io.github.ythibos.edi.domain.worker.WorkerAccount;
import io.github.ythibos.edi.domain.worker.WorkerAccountState;

public record WorkerUserReport(String owner, String copies, Optional<NamedAccount> account) {

    public static WorkerUserReport unnamed(String owner, String copies) {
        return new WorkerUserReport(owner, copies, Optional.empty());
    }

    public static WorkerUserReport named(String owner, String copies, WorkerAccount account, WorkerAccountState state) {
        return new WorkerUserReport(owner, copies, Optional.of(new NamedAccount(account, state)));
    }

    public record NamedAccount(WorkerAccount account, WorkerAccountState state) {
    }
}
