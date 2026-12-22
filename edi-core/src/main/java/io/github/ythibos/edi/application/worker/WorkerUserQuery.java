package io.github.ythibos.edi.application.worker;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.machine.OperatingSystemAccounts;
import io.github.ythibos.edi.domain.worker.WorkerAccount;

@Service
public class WorkerUserQuery {

    private final MachineProfile machine;
    private final OperatingSystemAccounts accounts;

    public WorkerUserQuery(MachineProfile machine, OperatingSystemAccounts accounts) {
        this.machine = machine;
        this.accounts = accounts;
    }

    public WorkerUserReport current() {
        return machine.workerAccount().map(this::named).orElseGet(() -> WorkerUserReport.unnamed(accounts.owner()));
    }

    private WorkerUserReport named(WorkerAccount account) {
        return WorkerUserReport.named(accounts.owner(), account, accounts.stateOf(account));
    }
}
