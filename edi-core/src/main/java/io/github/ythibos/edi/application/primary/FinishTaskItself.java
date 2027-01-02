package io.github.ythibos.edi.application.primary;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.PrimaryTaskStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.delivery.AskAboutCriteriaNotMet;
import io.github.ythibos.edi.application.delivery.DeliverAcceptedWork;
import io.github.ythibos.edi.application.delivery.DeliveryRecords;
import io.github.ythibos.edi.application.delivery.DoneClaims;
import io.github.ythibos.edi.application.delivery.DoneClaims.ClaimedDone;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.TaskStages;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.StageTrigger.FinishedByThePrimary;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class FinishTaskItself {

    private final TaskStore tasks;
    private final PrimaryTaskStore primaryTasks;
    private final DoneClaims claims;
    private final TaskStages stages;
    private final DeliveryRecords records;
    private final AskAboutCriteriaNotMet criteriaNotMet;
    private final DeliverAcceptedWork acceptedWork;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public FinishTaskItself(TaskStore tasks, PrimaryTaskStore primaryTasks, DoneClaims claims, TaskStages stages, DeliveryRecords records,
            AskAboutCriteriaNotMet criteriaNotMet, DeliverAcceptedWork acceptedWork, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.primaryTasks = primaryTasks;
        this.claims = claims;
        this.stages = stages;
        this.records = records;
        this.criteriaNotMet = criteriaNotMet;
        this.acceptedWork = acceptedWork;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Task finish(TaskReference reference, Actor actor) {
        TaskId task = transaction.execute(_ -> requireThePrimarysOwn(tasks.get(reference)));
        ClaimedDone claimed = claims.claimsOn(task);
        Task finished = transaction.execute(_ -> handedOver(task, claimed, actor));
        acceptedWork.deliver(task, claimed.request());
        return finished;
    }

    private TaskId requireThePrimarysOwn(Task task) {
        if (!primaryTasks.holds(task.id())) {
            throw new Refusal(Rule.TASK_STAGE, task.id() + " is not the primary's own: only a task taken with edi task take is finished with edi task"
                    + " finish, and a worker reports its own done.");
        }
        return task.id();
    }

    private Task handedOver(TaskId task, ClaimedDone claimed, Actor actor) {
        Task finished = stages.moved(tasks.get(task), new FinishedByThePrimary(claimed.done()), actor, clock.now());
        claimed.request().ifPresent(request -> records.deliveredAt(task, request));
        criteriaNotMet.onceDelivered(task, claimed.criteria());
        return finished;
    }
}
