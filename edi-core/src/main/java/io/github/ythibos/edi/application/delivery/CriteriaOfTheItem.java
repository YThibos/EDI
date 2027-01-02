package io.github.ythibos.edi.application.delivery;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.store.DispatchStore;
import io.github.ythibos.edi.adapter.store.PlanStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.domain.delivery.NumberedCriteria;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.AcceptanceCriteria;

@Component
public class CriteriaOfTheItem {

    private static final Logger LOG = LoggerFactory.getLogger(CriteriaOfTheItem.class);

    private final Forges forges;
    private final DispatchStore dispatches;
    private final TaskStore tasks;
    private final PlanStore plans;
    private final TransactionTemplate transaction;

    public CriteriaOfTheItem(Forges forges, DispatchStore dispatches, TaskStore tasks, PlanStore plans, TransactionTemplate transaction) {
        this.forges = forges;
        this.dispatches = dispatches;
        this.tasks = tasks;
        this.plans = plans;
        this.transaction = transaction;
    }

    public NumberedCriteria builtBy(Task task, ProjectEntry project, Dispatch dispatch) {
        if (task.intake().kind() != TaskKind.SHIP) {
            return NumberedCriteria.NONE;
        }
        return AcceptanceCriteria.inTheTasksRecord(task.notes(), dispatch.spec())
                .or(() -> criteriaOnItsIssue(task, project, dispatch))
                .map(AcceptanceCriteria::numbered)
                .orElse(NumberedCriteria.NONE);
    }

    public NumberedCriteria builtByOrNoneWhileUnread(Task task, ProjectEntry project, Dispatch dispatch) {
        try {
            return builtBy(task, project, dispatch);
        } catch (ProgramFailure unread) {
            LOG.warn("The acceptance criteria of {}'s item could not be read: {}", task.id(), unread.getMessage());
            return NumberedCriteria.NONE;
        }
    }

    private Optional<AcceptanceCriteria> criteriaOnItsIssue(Task task, ProjectEntry project, Dispatch dispatch) {
        return buildsAWholeIssue(task, project, dispatch)
                ? forges.serving(project.forge()).bodyOfTheIssueKeyed(project.forge(), dispatch.branch().workKey()).flatMap(AcceptanceCriteria::inTheTasksRecord)
                : Optional.empty();
    }

    private boolean buildsAWholeIssue(Task task, ProjectEntry project, Dispatch dispatch) {
        return project.forge() != null && !project.tracker().isExternal() && !followsAShipThatStands(dispatch, project)
                && !isASliceOfThePlanKeyed(dispatch.branch().workKey(), task);
    }

    private boolean followsAShipThatStands(Dispatch dispatch, ProjectEntry project) {
        return transaction.execute(_ -> dispatches.ofOtherTasksIn(project.project().name(), dispatch.task()).stream()
                .filter(other -> dispatch.branch().isAFollowUpOf(other.branch()))
                .map(other -> tasks.get(other.task()))
                .anyMatch(other -> other.intake().kind() == TaskKind.SHIP && other.stage() != TaskStage.DROPPED));
    }

    private boolean isASliceOfThePlanKeyed(WorkKey key, Task task) {
        return transaction.execute(_ -> plans.headingOfTheSlice(task.id())).filter(plan -> plan.key().equals(key)).isPresent();
    }
}
