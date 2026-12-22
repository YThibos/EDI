package io.github.ythibos.edi.application.worker;

import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome.Launched;
import io.github.ythibos.edi.application.dispatch.LaunchWorker;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerHealth;

@Service
public class RelaunchWorker {

    private static final String FULL_CONTEXT = "its context filled up";

    private final TaskStore tasks;
    private final WorkerStore workers;
    private final BoardStore boards;
    private final WorkerListQuery health;
    private final LaunchWorker launcher;
    private final TransactionTemplate transaction;

    public RelaunchWorker(TaskStore tasks, WorkerStore workers, BoardStore boards, WorkerListQuery health, LaunchWorker launcher,
            TransactionTemplate transaction) {
        this.tasks = tasks;
        this.workers = workers;
        this.boards = boards;
        this.health = health;
        this.launcher = launcher;
        this.transaction = transaction;
    }

    public Launched relaunch(TaskReference reference, Actor actor) {
        return relaunched(reference, RelaunchWorker::launchKindFor, actor);
    }

    public Launched relaunchFresh(TaskReference reference, Actor actor) {
        return relaunched(reference, _ -> LaunchKind.FRESH, actor);
    }

    private Launched relaunched(TaskReference reference, Function<Worker, LaunchKind> launchKind, Actor actor) {
        Task task = transaction.execute(_ -> tasks.get(reference));
        Worker latest = transaction.execute(_ -> WorkerLookup.servingTask(workers, task.id()));
        String because = lossOf(health.judged(latest).health(), latest);
        requireNoHoldBeyondItsBoards(task, transaction.execute(_ -> boards.decisionsAskedOnTheBoardsOf(task.id())));
        return launcher.relaunch(task.id(), launchKind.apply(latest), null, null, because, actor);
    }

    private static String lossOf(WorkerHealth health, Worker worker) {
        return switch (health) {
            case WorkerHealth.Dead dead -> worker.hasAFullContext() ? FULL_CONTEXT : dead.cause().sentence();
            case WorkerHealth.Stopped _ -> worker.hasAFullContext() ? FULL_CONTEXT : "it was stopped";
            case WorkerHealth.LaunchFailed _ -> "its launch failed";
            case WorkerHealth.Finished _ -> "its session ended";
            case WorkerHealth.ContextFull _ -> throw new Refusal(Rule.RELAUNCH_STOPPED_FIRST, worker.id()
                    + "'s context is full and its session still runs; stop it first with edi worker"
                    + " stop, then relaunch it for a fresh session with a handover.");
            case WorkerHealth.Starting _, WorkerHealth.Busy _, WorkerHealth.Idle _, WorkerHealth.Waiting _, WorkerHealth.LimitParked _,
                    WorkerHealth.StoppedOnAnError _ ->
                    throw new Refusal(Rule.RELAUNCH_STOPPED_FIRST, worker.id() + " is still running; stop it first with edi worker stop, then relaunch it.");
        };
    }

    private static LaunchKind launchKindFor(Worker worker) {
        return worker.hasAFullContext() ? LaunchKind.FRESH : LaunchKind.RESUME;
    }

    private static void requireNoHoldBeyondItsBoards(Task task, List<DecisionNumber> askedOnItsBoards) {
        if (task.isHeldBeyondItsBoards(askedOnItsBoards)) {
            throw new Refusal(Rule.TASK_HOLD, task.id() + " is held: " + task.reasonsItWaits() + ".");
        }
    }
}
