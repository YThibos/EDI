package io.github.ythibos.edi.application.worker;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionsOfATask;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StatusReported;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerSent;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerQuestion;

@Service
public class SteerWorker {

    private final TaskStore tasks;
    private final WorkerStore workers;
    private final DecisionStore decisions;
    private final InboxStore inbox;
    private final EventLog events;
    private final InboxNotice notice;
    private final HandoverStages handovers;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SteerWorker(TaskStore tasks, WorkerStore workers, DecisionStore decisions, InboxStore inbox, EventLog events, InboxNotice notice,
            HandoverStages handovers, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.workers = workers;
        this.decisions = decisions;
        this.inbox = inbox;
        this.events = events;
        this.notice = notice;
        this.handovers = handovers;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Steered steer(TaskReference reference, String body, StatusKey resolves, Actor actor) {
        StoredSteer stored = transaction.execute(_ -> changing(stored(WorkerLookup.servingTask(workers, tasks.get(reference).id()), body, resolves, actor),
                actor));
        return announced(stored);
    }

    public Steered carryOn(TaskId task, String body) {
        return announced(transaction.execute(_ -> stored(WorkerLookup.servingTask(workers, task), body, null, Actor.CORE)));
    }

    public Optional<StoredSteer> carryTheAnswerOf(Decision answered, Actor actor) {
        return transaction.execute(_ -> workers.latestOf(answered.task())
                .flatMap(worker -> worker.openQuestion()
                        .map(question -> changing(stored(worker, answered.answerForItsWorker(), keySettledBy(answered, question), actor), actor))));
    }

    public Optional<StoredSteer> changedWithoutItsWorker(TaskId task, ChangeCause cause, Actor actor, Instant at) {
        return handedBack(task, cause, doneAgainAfter(cause), actor, at);
    }

    public Optional<StoredSteer> baseMovedUnder(TaskId task, MergeRequestView merged, Actor actor, Instant at) {
        handovers.changed(task, ChangeCause.BASE_MOVED, actor, at);
        return storedForItsWorker(task, catchUpWithTheBaseAfter(merged), actor);
    }

    public Steered announced(StoredSteer stored) {
        return new Steered(stored.message(), stored.worker(), notice.deliver(stored.worker(), stored.message()));
    }

    private Optional<StoredSteer> handedBack(TaskId task, ChangeCause cause, String body, Actor actor, Instant at) {
        if (!handovers.changed(task, cause, actor, at)) {
            return Optional.empty();
        }
        return storedForItsWorker(task, body, actor);
    }

    private Optional<StoredSteer> storedForItsWorker(TaskId task, String body, Actor actor) {
        return workers.latestOf(task).filter(worker -> !worker.isRetired()).map(worker -> stored(worker, body, null, actor));
    }

    private StoredSteer changing(StoredSteer stored, Actor actor) {
        handovers.changed(stored.message().task(), ChangeCause.STEER_SENT, actor, stored.message().createdAt());
        return stored;
    }

    private StoredSteer stored(Worker worker, String body, StatusKey resolves, Actor actor) {
        Instant now = clock.now();
        TaskId task = worker.id().task();
        InboxMessage message = InboxMessage.sent(task, inbox.nextNumber(task), body, resolves, now);
        inbox.save(message);
        events.record(new SteerSent(task, message.number(), resolves), actor, now);
        if (resolves != null) {
            recordResolved(worker, message, actor, now);
        }
        return new StoredSteer(message, worker);
    }

    private void recordResolved(Worker worker, InboxMessage message, Actor actor, Instant now) {
        StatusReport resolved = StatusReport.resolvedBy(message.resolves(), message.number());
        events.record(new StatusReported(message.task(), worker.id(), resolved), actor, now);
    }

    private StatusKey keySettledBy(Decision answered, WorkerQuestion question) {
        return decisionsOf(answered).answers(answered, question) ? question.key() : null;
    }

    private DecisionsOfATask decisionsOf(Decision answered) {
        return new DecisionsOfATask(decisions.everyOneOfTask(answered.task()), events.firstRaisesOn(answered.task()));
    }

    private static String doneAgainAfter(ChangeCause cause) {
        return "Your task is changing again because " + cause.sentence() + ". Check its merge request, and once it holds, report done again with"
                + " edi status done.";
    }

    private static String catchUpWithTheBaseAfter(MergeRequestView merged) {
        return "Your task is changing again because " + ChangeCause.BASE_MOVED.sentence() + ": " + merged.address() + " was merged into "
                + merged.targetBranch() + ". Merge " + merged.targetBranch() + " into your branch with a merge commit, never a rebase, re-run your"
                + " pipeline, and once your request holds, report done again with edi status done.";
    }

    public record Steered(InboxMessage message, Worker worker, SteerDelivery delivery) {
    }

    public record StoredSteer(InboxMessage message, Worker worker) {
    }
}
