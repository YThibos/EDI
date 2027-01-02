package io.github.ythibos.edi.application.fleet;

import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.delivery.StepsAfterLanding;
import io.github.ythibos.edi.domain.delivery.CheckedStep;

@Service
public class CheckedForTheCaptainQuery {

    private final TaskStore tasks;
    private final StepsAfterLanding stepsAfterLanding;
    private final TransactionOperations transaction;

    public CheckedForTheCaptainQuery(TaskStore tasks, StepsAfterLanding stepsAfterLanding, TransactionOperations transaction) {
        this.tasks = tasks;
        this.stepsAfterLanding = stepsAfterLanding;
        this.transaction = transaction;
    }

    public List<StepCheckedForTheCaptain> latestFirst() {
        return transaction.execute(_ -> stepsAfterLanding.landings().stream()
                .flatMap(landing -> landing.stepsTickedOnEvidence().stream())
                .sorted(Comparator.comparing((CheckedStep checked) -> checked.evidence().at()).reversed())
                .map(checked -> new StepCheckedForTheCaptain(tasks.get(checked.step().task()), tasks.get(checked.step().writtenBy()), checked))
                .toList());
    }
}
