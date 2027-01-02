package io.github.ythibos.edi.application.brief;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.domain.delivery.NumberedCriteria;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.WalkThroughLimit;
import io.github.ythibos.edi.domain.dispatch.ChosenRoute;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.worker.WorkerId;

public record BriefFacts(
        Task task,
        WorkerId worker,
        ProjectEntry project,
        Dispatch dispatch,
        ChosenRoute route,
        BaseBranch base,
        Path worktree,
        Path taskDirectory,
        String ediSocket,
        String craftRules,
        String plan,
        boolean asksForTheTimeWorked,
        List<StepAfterLanding> openStepsBeside,
        List<StepAfterLanding> openStops,
        WalkThroughLimit walkThrough,
        NumberedCriteria criteria) {

    public BriefFacts {
        Objects.requireNonNull(task, "A brief is for a task.");
        Objects.requireNonNull(worker, "A brief is for a worker.");
        Objects.requireNonNull(project, "A brief names the project's rules.");
        Objects.requireNonNull(dispatch, "A brief follows the task's dispatch.");
        Objects.requireNonNull(route, "A brief names the route its worker runs on.");
        Objects.requireNonNull(base, "A brief names the base branch.");
        Objects.requireNonNull(walkThrough, "A brief says how many looks a ticket's walk-through holds.");
        Objects.requireNonNull(criteria, "A brief knows the numbered criteria of its item, if only that there are none.");
        if (project.craftRules() && (craftRules == null || craftRules.isBlank())) {
            throw new IllegalArgumentException(project.project().name() + " follows the craft rules, so its brief carries their text.");
        }
        openStepsBeside = List.copyOf(openStepsBeside);
        openStops = List.copyOf(openStops);
    }

    public WorkersCopy copy() {
        return new WorkersCopy(project.projectClone(), worktree, task.id(), dispatch.branch());
    }

    public Path reportPath() {
        return taskDirectory.resolve("report.md");
    }

    public Path intentPath() {
        return taskDirectory.resolve("intent.md");
    }

    public DeliveryMode delivery() {
        return task.intake().deliveryOr(project.delivery());
    }

    public boolean deliversThroughThePipeline() {
        return task.intake().kind() == TaskKind.SHIP && delivery() == DeliveryMode.DRAFT_REVIEW;
    }

    public boolean followsAPlan() {
        return plan != null;
    }

    public BriefFacts askingToAccountFor(NumberedCriteria numbered) {
        return new BriefFacts(task, worker, project, dispatch, route, base, worktree, taskDirectory, ediSocket, craftRules, plan, asksForTheTimeWorked,
                openStepsBeside, openStops, walkThrough, numbered);
    }

    BriefFacts asCountedForItsLength() {
        Task unnoted = new Task(task.id(), task.intake(), task.stage(), "", task.holds(), task.created(), task.closed());
        return new BriefFacts(unnoted, worker, project, dispatch, route, base, worktree, taskDirectory, ediSocket, craftRules, null, asksForTheTimeWorked,
                List.of(), List.of(), walkThrough, criteria);
    }
}
