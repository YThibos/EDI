package io.github.ythibos.edi.application.worker;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.machine.OperatingSystemAccounts;
import io.github.ythibos.edi.domain.worker.WorkerAccount;

@Service
public class WorkerUserQuery {

    private final MachineProfile machine;
    private final OperatingSystemAccounts accounts;
    private final WorkersRoot workersRoot;

    public WorkerUserQuery(MachineProfile machine, OperatingSystemAccounts accounts, WorkersRoot workersRoot) {
        this.machine = machine;
        this.accounts = accounts;
        this.workersRoot = workersRoot;
    }

    public WorkerUserReport current() {
        return machine.workerAccount().map(this::named).orElseGet(() -> WorkerUserReport.unnamed(accounts.owner(), copies()));
    }

    private WorkerUserReport named(WorkerAccount account) {
        return WorkerUserReport.named(accounts.owner(), copies(), account, accounts.stateOf(account));
    }

    private String copies() {
        return workersRoot.copies().toString();
    }
}
