package io.github.ythibos.edi.application.delivery;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.application.decision.RaiseDecision;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.AccountedCriteria;
import io.github.ythibos.edi.domain.delivery.CriteriaNotMet;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class AskAboutCriteriaNotMet {

    private final DecisionStore decisions;
    private final RaiseDecision raiseDecision;
    private final TransactionTemplate transaction;

    public AskAboutCriteriaNotMet(DecisionStore decisions, RaiseDecision raiseDecision, TransactionTemplate transaction) {
        this.decisions = decisions;
        this.raiseDecision = raiseDecision;
        this.transaction = transaction;
    }

    public void onceDelivered(TaskId task, AccountedCriteria accounted) {
        CriteriaNotMet notMet = new CriteriaNotMet(task, accounted);
        transaction.executeWithoutResult(_ -> {
            if (notMet.isToBeAskedAfter(decisions.everyOneOfTask(task))) {
                raiseDecision.raise(new TaskReference.ById(task), notMet.card(), Actor.CORE);
            }
        });
    }
}
