package io.github.ythibos.edi.application.delivery;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.FailedChecks;
import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestReading;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class ReadTheForge {

    private final WorkerContext context;
    private final Forges forges;
    private final TransactionTemplate transaction;

    public ReadTheForge(WorkerContext context, Forges forges, TransactionTemplate transaction) {
        this.context = context;
        this.forges = forges;
        this.transaction = transaction;
    }

    public Issue issueFor(TaskId task, int number) {
        RegisteredForge forge = forgeOf(task);
        return forges.serving(forge).issue(forge, number);
    }

    public MergeRequestReading mergeRequestFor(TaskId task, int number) {
        RegisteredForge forge = forgeOf(task);
        return forges.serving(forge).read(forge, new MergeRequestAddress(forge.repository(), number));
    }

    public FailedChecks failedChecksOnTheRequestOf(TaskId task) {
        Workplace workplace = workplaceOf(task);
        RegisteredForge forge = workplace.project().requireForge();
        MergeRequestView request = MergeRequestView.openAmong(forges.serving(forge).mergeRequestsFrom(forge, workplace.dispatch().branch()))
                .orElseThrow(() -> new Refusal(Rule.OWN_REQUEST_READ, task + " has no open merge request from " + workplace.dispatch().branch()
                        + ", so there is no failed log to read."));
        return new FailedChecks(request.address(), request.headCommit(), forges.serving(forge).failedLogsOn(forge, request.address()));
    }

    private RegisteredForge forgeOf(TaskId task) {
        return workplaceOf(task).project().requireForge();
    }

    private Workplace workplaceOf(TaskId task) {
        return transaction.execute(_ -> context.of(task));
    }
}
