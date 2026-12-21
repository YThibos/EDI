package io.github.ythibos.edi.application.dispatch;

import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.store.AdoptionStore;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchKind;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.dispatch.DispatchCategory;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Adoption;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskKind;

@Component
public class TaskBranches {

    private final DispatchStore dispatches;
    private final AdoptionStore adoptions;

    public TaskBranches(DispatchStore dispatches, AdoptionStore adoptions) {
        this.dispatches = dispatches;
        this.adoptions = adoptions;
    }

    public static ProjectName onlyProjectOf(Task task) {
        List<ProjectName> projects = task.intake().projects();
        if (projects.size() != 1) {
            throw new Refusal(Rule.ONE_PROJECT, task.id() + " works on " + projects.size()
                    + " projects, and its work is done in the isolated copy of exactly one.");
        }
        return projects.getFirst();
    }

    public BranchName firstBranchOf(Task task, ProjectEntry project, DispatchCategory category) {
        return adoptions.of(task.id()).map(Adoption::branch).orElseGet(() -> branchFor(task, project, category));
    }

    private BranchName branchFor(Task task, ProjectEntry project, DispatchCategory category) {
        BranchKind kind = branchKindFor(task, project, category);
        WorkKey key = requireWorkKey(task);
        return BranchName.forWorkBeside(kind, key, branchesOfOtherTasksOn(key));
    }

    private static BranchKind branchKindFor(Task task, ProjectEntry project, DispatchCategory category) {
        BranchKind kind = task.intake().kind() == TaskKind.SCOUT ? BranchKind.RESEARCH : category.branch();
        if (!project.branchKinds().contains(kind)) {
            throw new Refusal(Rule.BRANCH_KIND, project.project().name() + " takes no " + kind.word() + " branches; its registry entry allows "
                    + project.branchKinds().stream().map(BranchKind::word).sorted().toList() + ".");
        }
        return kind;
    }

    private static WorkKey requireWorkKey(Task task) {
        WorkKey key = task.intake().workKey();
        if (key == null) {
            throw new Refusal(Rule.WORK_KEY, task.id() + " has no work key, and a branch carries one; give the task its key first.");
        }
        return key;
    }

    private List<BranchName> branchesOfOtherTasksOn(WorkKey key) {
        return Stream.concat(dispatches.branchesOfTasksKeyedOn(key).stream(), adoptions.branchesOfTasksKeyedOn(key).stream()).toList();
    }
}
