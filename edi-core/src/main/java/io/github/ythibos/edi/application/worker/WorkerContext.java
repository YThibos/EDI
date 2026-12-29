package io.github.ythibos.edi.application.worker;

import java.nio.file.Path;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Pipeline.ValidatedBranch;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;

@Component
public class WorkerContext {

    private final WorkersRoot workersRoot;
    private final TaskStore tasks;
    private final DispatchStore dispatches;
    private final ProjectRegistry registry;

    public WorkerContext(WorkersRoot workersRoot, TaskStore tasks, DispatchStore dispatches, ProjectRegistry registry) {
        this.workersRoot = workersRoot;
        this.tasks = tasks;
        this.dispatches = dispatches;
        this.registry = registry;
    }

    public Workplace of(TaskId id) {
        Task task = tasks.get(id);
        ProjectEntry project = registry.entryOf(task.intake().projects().getFirst());
        Dispatch dispatch = dispatches.of(id).orElseThrow(() -> new Refusal(Rule.TASK_DISPATCHED, id + " was never dispatched."));
        BaseBranch base = task.intake().base() == null ? project.requireBase() : task.intake().base();
        return new Workplace(task, project, dispatch, base, workersRoot.copyOf(project.project().name(), id), workersRoot.taskDirectory(id));
    }

    public record Workplace(Task task, ProjectEntry project, Dispatch dispatch, BaseBranch base, Path worktree, Path taskDirectory) {

        private static final String REPORT_FILE = "report.md";
        private static final String INTENT_FILE = "intent.md";

        public WorkersCopy copy() {
            return new WorkersCopy(project.projectClone(), worktree, task.id(), dispatch.branch());
        }

        public ValidatedBranch validatedBranch() {
            return new ValidatedBranch(worktree, project.projectClone(), dispatch.branch());
        }

        public String baseRef() {
            return "origin/" + base;
        }

        public DeliveryMode delivery() {
            return task.intake().deliveryOr(project.delivery());
        }

        public TaskKind kind() {
            return task.intake().kind();
        }

        public boolean isAShip() {
            return kind() == TaskKind.SHIP;
        }

        public boolean followsARequest() {
            return isAShip() && delivery() == DeliveryMode.DRAFT_REVIEW && project.forge() != null;
        }

        public Path report() {
            return taskDirectory.resolve(REPORT_FILE);
        }

        public Path intent() {
            return taskDirectory.resolve(INTENT_FILE);
        }
    }
}
