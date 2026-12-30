package io.github.ythibos.edi.application.primary;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.DispatchRulesFile;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.PrimaryTaskStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.authority.CaptainsWordEvidence;
import io.github.ythibos.edi.application.delivery.CloneRefreshes;
import io.github.ythibos.edi.application.dispatch.IsolatedCopies;
import io.github.ythibos.edi.application.dispatch.TaskBranches;
import io.github.ythibos.edi.application.dispatch.WorkerPlaces;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.dispatch.DispatchCategory;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.StageTrigger.TakenByThePrimary;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.Wait;

@Service
public class TakeTaskItself {

    private final WorkersRoot workersRoot;
    private final TaskStore tasks;
    private final DispatchStore dispatches;
    private final PrimaryTaskStore primaryTasks;
    private final ProjectRegistry registry;
    private final MachineProfile machine;
    private final DispatchRulesFile rulesFile;
    private final TaskBranches branches;
    private final WorkerPlaces places;
    private final CloneRefreshes refreshes;
    private final IsolatedCopies copies;
    private final CaptainsWordEvidence captainsWord;
    private final TaskStages stages;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public TakeTaskItself(WorkersRoot workersRoot, TaskStore tasks, DispatchStore dispatches, PrimaryTaskStore primaryTasks, ProjectRegistry registry,
            MachineProfile machine, DispatchRulesFile rulesFile, TaskBranches branches, WorkerPlaces places, CloneRefreshes refreshes, IsolatedCopies copies,
            CaptainsWordEvidence captainsWord, TaskStages stages, Clock clock, TransactionTemplate transaction) {
        this.workersRoot = workersRoot;
        this.tasks = tasks;
        this.dispatches = dispatches;
        this.primaryTasks = primaryTasks;
        this.registry = registry;
        this.machine = machine;
        this.rulesFile = rulesFile;
        this.branches = branches;
        this.places = places;
        this.refreshes = refreshes;
        this.copies = copies;
        this.captainsWord = captainsWord;
        this.stages = stages;
        this.clock = clock;
        this.transaction = transaction;
    }

    public TakenTask take(TaskReference reference, CategoryId category, CallingSession calling, Actor actor) {
        TaskId task = transaction.execute(_ -> tasks.get(reference).id());
        captainsWord.requireSaidForActOnTask(calling, task, CaptainWordAct.DO_IT_YOURSELF);
        Taking taking = transaction.execute(_ -> taking(task, category));
        refreshes.requireFresh(taking.project().project().name());
        Path copy = copies.prepare(taking.project(), task, taking.dispatch().branch(), taking.base());
        prepareTheTaskDirectoryOf(task);
        transaction.executeWithoutResult(_ -> recordTheTaking(taking, actor));
        return new TakenTask(task, taking.dispatch().branch(), copy, workersRoot.taskDirectory(task));
    }

    private Taking taking(TaskId id, CategoryId category) {
        Task task = tasks.get(id);
        task.requireFreeToWork();
        ProjectEntry project = registry.entryOf(TaskBranches.onlyProjectOf(task));
        task.transitions().move(task.stage(), takenByThePrimary(task, project));
        places.requireNobodyServes(id);
        Dispatch dispatch = dispatches.of(id).map(Dispatch::undeferred).orElseGet(() -> firstDispatchOf(task, project, category));
        return new Taking(task, project, dispatch, baseOf(task, project));
    }

    private TakenByThePrimary takenByThePrimary(Task task, ProjectEntry project) {
        List<TaskId> unmetWaits = tasks.waitsOf(task).stream().filter(wait -> !wait.isMet()).map(Wait::task).toList();
        return new TakenByThePrimary(task.holds(), unmetWaits, project.validatesItsDraftsForReview(task.intake()));
    }

    private Dispatch firstDispatchOf(Task task, ProjectEntry project, CategoryId category) {
        DispatchCategory itsCategory = rulesFile.validatedAgainst(machine.workers().models()).category(category);
        return Dispatch.requested(task.id(), itsCategory.id(), branches.firstBranchOf(task, project, itsCategory), "", null, null, clock.now());
    }

    private static BaseBranch baseOf(Task task, ProjectEntry project) {
        return task.intake().base() == null ? project.requireBase() : task.intake().base();
    }

    private void prepareTheTaskDirectoryOf(TaskId task) {
        try {
            Files.createDirectories(workersRoot.taskDirectory(task));
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private void recordTheTaking(Taking taking, Actor actor) {
        Task task = tasks.get(taking.task().id());
        dispatches.save(taking.dispatch());
        primaryTasks.taken(task.id(), clock.now());
        stages.moved(task, takenByThePrimary(task, taking.project()), actor, clock.now());
    }

    public record TakenTask(TaskId task, BranchName branch, Path copy, Path taskDirectory) {
    }

    private record Taking(Task task, ProjectEntry project, Dispatch dispatch, BaseBranch base) {
    }
}
