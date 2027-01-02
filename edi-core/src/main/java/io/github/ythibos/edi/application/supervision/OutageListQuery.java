package io.github.ythibos.edi.application.supervision;

import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.adapter.store.OutageStore;
import io.github.ythibos.edi.adapter.store.RecoveryCostStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.delivery.PushedWorkCheck;
import io.github.ythibos.edi.application.supervision.OutageList.UnpushedWork;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.recovery.OutageEntry;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;

@Service
public class OutageListQuery {

    private final OutageStore outages;
    private final TaskStore tasks;
    private final WorkerStore workers;
    private final DispatchStore dispatches;
    private final InboxStore inbox;
    private final RecoveryCostStore recoveryCosts;
    private final CurrentRoutes routes;
    private final PushedWorkCheck pushedWork;
    private final WorkersRoot workersRoot;
    private final TransactionTemplate transaction;

    public OutageListQuery(OutageStore outages, TaskStore tasks, WorkerStore workers, DispatchStore dispatches, InboxStore inbox,
            RecoveryCostStore recoveryCosts, CurrentRoutes routes, PushedWorkCheck pushedWork, WorkersRoot workersRoot,
            TransactionTemplate transaction) {
        this.outages = outages;
        this.tasks = tasks;
        this.workers = workers;
        this.dispatches = dispatches;
        this.inbox = inbox;
        this.recoveryCosts = recoveryCosts;
        this.routes = routes;
        this.pushedWork = pushedWork;
        this.workersRoot = workersRoot;
        this.transaction = transaction;
    }

    public OutageList list() {
        routes.readThePrioritiesOf(transaction.execute(_ -> outages.open().stream().map(OutageEntry::task).toList()));
        List<OutageList.Entry> entries = transaction.execute(_ -> outages.open().stream().map(this::entryOf).toList());
        return new OutageList(entries.stream().map(this::withUnpushedWork).toList(), transaction.execute(_ -> recoveryCosts.all()));
    }

    private OutageList.Entry entryOf(OutageEntry entry) {
        Task task = tasks.get(entry.task());
        Worker worker = workers.get(entry.worker()).orElseThrow();
        int unread = (int) inbox.unacknowledgedOf(task.id()).stream().filter(message -> !message.isReceived()).count();
        return new OutageList.Entry(entry, task, worker, routes.chosenFor(task, dispatches.of(task.id()).orElseThrow()).route(), unread, UnpushedWork.UNVERIFIED,
                workersRoot.copyOf(projectOf(task), task.id()));
    }

    private static ProjectName projectOf(Task task) {
        return task.intake().projects().getFirst();
    }

    private OutageList.Entry withUnpushedWork(OutageList.Entry entry) {
        return new OutageList.Entry(entry.entry(), entry.task(), entry.worker(), entry.routeNow(), entry.unreadMessages(),
                unpushedWorkIn(entry), entry.worktree());
    }

    private UnpushedWork unpushedWorkIn(OutageList.Entry entry) {
        TaskId task = entry.task().id();
        ProjectName project = projectOf(entry.task());
        BranchName branch = transaction.execute(_ -> dispatches.of(task)).orElseThrow().branch();
        try {
            return new UnpushedWork(pushedWork.commitsOf(project, task, branch), pushedWork.leavesChangesUncommitted(project, task, branch));
        } catch (ProgramFailure | Refusal unreadable) {
            return UnpushedWork.UNVERIFIED;
        }
    }
}
