package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.git.FileTrees;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.board.BoardListeners;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardRetired;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerRetired;
import io.github.ythibos.edi.domain.landing.LandedWork;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.CaptainsWord;
import io.github.ythibos.edi.domain.task.Leftover;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;

@Component
public class CopyRetirement {

    private final EdiHome home;
    private final WorkerStore workers;
    private final BoardStore boards;
    private final EventLog events;
    private final WorkersRoot workersRoot;
    private final WorkersCopies copies;
    private final LandedWorkCheck landedWork;
    private final WorkerRuntime runtime;
    private final BoardListeners boardListeners;
    private final FollowUpCarriage followUps;
    private final TransactionTemplate transaction;

    public CopyRetirement(EdiHome home, WorkerStore workers, BoardStore boards, EventLog events, WorkersRoot workersRoot,
            WorkersCopies copies, LandedWorkCheck landedWork, WorkerRuntime runtime,
            BoardListeners boardListeners, FollowUpCarriage followUps, TransactionTemplate transaction) {
        this.home = home;
        this.workers = workers;
        this.boards = boards;
        this.events = events;
        this.workersRoot = workersRoot;
        this.copies = copies;
        this.landedWork = landedWork;
        this.runtime = runtime;
        this.boardListeners = boardListeners;
        this.followUps = followUps;
        this.transaction = transaction;
    }

    public void requireNoWorkerAtWork(Workplace workplace, String remedy) {
        transaction.execute(_ -> workers.latestOf(workplace.task().id()))
                .filter(worker -> !worker.isRetired() && !worker.handedItsWorkOver() && runtime.isRunning(worker.window()))
                .ifPresent(working -> {
                    throw new Refusal(Rule.NO_WORKER_AT_WORK, working.id() + " still works on " + workplace.task().id() + "; " + remedy);
                });
    }

    public void removeNestedRepositories(Workplace workplace) {
        WorkersCopy copy = workplace.copy();
        if (copies.isThere(copy)) {
            copies.uncommittedWorkIn(copy, copies.headOf(copy)).nestedRepositories().forEach(nested -> FileTrees.delete(copy.directory().resolve(nested)));
        }
    }

    public void retireLanded(Workplace workplace) {
        closeTheWindowsOf(workplace);
        requireNothingLeftBehind(workplace);
        remove(workplace);
    }

    public void retireDiscarding(Workplace workplace, CaptainsWord word, LandedWork landed) {
        followUps.requireCarriedWhenFollowedUp(workplace, word, landed);
        closeTheWindowsOf(workplace);
        remove(workplace);
    }

    public void retireWorkers(TaskId task, String because, Instant now, Actor actor) {
        workers.allOf(task).stream().filter(worker -> !worker.isRetired()).forEach(worker -> retired(worker, because, now, actor));
    }

    public void retireBoards(TaskId task, Instant now, Actor actor) {
        boards.listeningOf(task).forEach(board -> retired(board, now, actor));
    }

    public void stopListeningFor(TaskId task) {
        boardListeners.forget(task);
    }

    public Set<Leftover> leftoversOf(Workplace workplace) {
        Set<Leftover> leftovers = EnumSet.noneOf(Leftover.class);
        if (copies.isThere(workplace.copy())) {
            leftovers.add(Leftover.COPY);
        }
        if (copies.lastReadBranchOf(workplace.copy()).isPresent()) {
            leftovers.add(Leftover.BRANCH);
        }
        if (workers.allOf(workplace.task().id()).stream().anyMatch(worker -> !worker.isRetired())) {
            leftovers.add(Leftover.WORKER);
        }
        if (!boards.listeningOf(workplace.task().id()).isEmpty()) {
            leftovers.add(Leftover.BOARD);
        }
        return leftovers;
    }

    private void closeTheWindowsOf(Workplace workplace) {
        incarnationsOf(workplace).stream().filter(worker -> !worker.isRetired()).forEach(worker -> runtime.close(worker.window()));
    }

    private void requireNothingLeftBehind(Workplace workplace) {
        LandedWork left = landedWork.of(workplace);
        if (!left.isLanded()) {
            throw new Refusal(Rule.LANDED_BEFORE_DISCARD, "The isolated copy of " + workplace.task().id() + " is kept, because it holds work that is not landed: "
                    + String.join("; ", left.findings()) + ".");
        }
    }

    private void remove(Workplace workplace) {
        TaskId task = workplace.task().id();
        FileTrees.delete(workplace.worktree());
        FileTrees.delete(workersRoot.hooksOf(task));
        copies.forget(workplace.copy());
        incarnationsOf(workplace).forEach(worker -> FileTrees.delete(home.workerState(worker.id())));
    }

    private List<Worker> incarnationsOf(Workplace workplace) {
        return transaction.execute(_ -> workers.allOf(workplace.task().id()));
    }

    private void retired(Worker worker, String because, Instant now, Actor actor) {
        workers.update(worker.retired(now));
        events.record(new WorkerRetired(worker.id().task(), worker.id(), because), actor, now);
    }

    private void retired(Board board, Instant now, Actor actor) {
        boards.update(board.retired(now));
        events.record(new BoardRetired(board.task(), board.id()), actor, now);
    }
}
