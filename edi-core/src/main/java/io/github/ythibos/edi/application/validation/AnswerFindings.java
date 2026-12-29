package io.github.ythibos.edi.application.validation;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.FindingsAnswered;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.FindingAnswer;
import io.github.ythibos.edi.domain.validation.ReviewHistory;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;

@Service
public class AnswerFindings {

    private final ValidationStore validations;
    private final WorkerContext context;
    private final Git git;
    private final WorkersCopies copies;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public AnswerFindings(ValidationStore validations, WorkerContext context, Git git, WorkersCopies copies, EventLog events, Clock clock,
            TransactionTemplate transaction) {
        this.validations = validations;
        this.context = context;
        this.git = git;
        this.copies = copies;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Validation answer(TaskId task, StageName stage, List<Integer> numbers, FindingAnswer answer, Actor actor) {
        Validation latest = transaction.execute(_ -> latestOfRecord(task));
        if (!answer.isADismissal()) {
            requireAFixOnTopOf(latest, transaction.execute(_ -> context.of(task)).copy());
        }
        return transaction.execute(_ -> recorded(latestOfRecord(task), stage, numbers, answer, actor));
    }

    private Validation latestOfRecord(TaskId task) {
        return ReviewHistory.of(validations.of(task)).ofRecord().reversed().stream().findFirst()
                .orElseThrow(() -> new Refusal(Rule.VALIDATION_ANSWER, task + " has no validation of record, so it has no finding to answer."));
    }

    private void requireAFixOnTopOf(Validation validation, WorkersCopy copy) {
        String head = copies.headOf(copy);
        if (validation.validates(head) || !git.isAncestor(copy.projectClone(), validation.head(), head)) {
            throw new Refusal(Rule.VALIDATION_ANSWER, "A finding is fixed by a commit on top of " + validation.head() + ", the head "
                    + validation.id() + " validated; commit the fix on top of it first, never by rewriting history.");
        }
    }

    private Validation recorded(Validation latest, StageName stage, List<Integer> numbers, FindingAnswer answer, Actor actor) {
        Instant now = clock.now();
        Validation answered = latest.answered(stage, numbers, answer);
        validations.save(answered);
        events.record(new FindingsAnswered(answered, stage, numbers, answer), actor, now);
        return answered;
    }
}
