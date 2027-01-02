package io.github.ythibos.edi.application.worker;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.BaseMoveSteerStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.adapter.store.PrimaryTaskStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionsOfATask;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.CriteriaNotMet;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.PrimaryTaskChanging;
import io.github.ythibos.edi.domain.event.DomainEvent.StatusReported;
import io.github.ythibos.edi.domain.event.DomainEvent.SteerSent;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerQuestion;

@Service
public class SteerWorker {

    private final TaskStore tasks;
    private final WorkerStore workers;
    private final PrimaryTaskStore primaryTasks;
    private final DecisionStore decisions;
    private final InboxStore inbox;
    private final BaseMoveSteerStore baseMoves;
    private final EventLog events;
    private final InboxNotice notice;
    private final HandoverStages handovers;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SteerWorker(TaskStore tasks, WorkerStore workers, PrimaryTaskStore primaryTasks, DecisionStore decisions, InboxStore inbox,
            BaseMoveSteerStore baseMoves, EventLog events, InboxNotice notice, HandoverStages handovers, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.workers = workers;
        this.primaryTasks = primaryTasks;
        this.decisions = decisions;
        this.inbox = inbox;
        this.baseMoves = baseMoves;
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
        return transaction.execute(_ -> carriedToTheOpenQuestion(answered, actor).or(() -> carriedToTheDeliverySentBack(answered, actor)));
    }

    public Optional<StoredSteer> changedWithoutItsWorker(TaskId task, ChangeCause cause, Actor actor, Instant at) {
        return handedBack(task, cause, actor, at);
    }

    public Optional<StoredSteer> baseMovedUnder(TaskId task, WorkKey key, MergeRequestView merged, Actor actor, Instant at) {
        BaseBranch target = new BaseBranch(merged.targetBranch());
        if (merged.landedCommit() != null && !firstSteerFor(task, target, merged.landedCommit(), at)) {
            return Optional.empty();
        }
        handovers.changed(task, ChangeCause.BASE_MOVED, actor, at);
        String why = mergedInto(merged);
        return storedForItsWorker(task, why, catchUpWithTheBaseAfter(why, merged, key), actor);
    }

    public Optional<StoredSteer> baseMovedPast(TaskId task, WorkKey key, BaseBranch target, String targetCommit, Actor actor, Instant at) {
        if (!firstSteerFor(task, target, targetCommit, at)) {
            return Optional.empty();
        }
        handovers.changed(task, ChangeCause.BASE_MOVED, actor, at);
        String why = movedTo(target, targetCommit);
        return storedForItsWorker(task, why, catchUpWithTheTarget(why, target, key), actor);
    }

    public Optional<StoredSteer> checksFailOn(TaskId task, MergeRequestAddress request, String head, Actor actor) {
        String why = checksFailingOn(request, head);
        return storedForItsWorker(task, why, fixTheChecksAfter(why), actor).map(stored -> changing(stored, actor));
    }

    public Optional<StoredSteer> requestHeldBack(TaskId task, String why, Actor actor) {
        return storedForItsWorker(task, why, validateAgainAfter(why), actor).map(stored -> changing(stored, actor));
    }

    public Steered announced(StoredSteer stored) {
        return new Steered(stored.message(), stored.worker(), notice.deliver(stored.worker(), stored.message()));
    }

    private Optional<StoredSteer> carriedToTheOpenQuestion(Decision answered, Actor actor) {
        return workers.latestOf(answered.task())
                .flatMap(worker -> worker.openQuestion()
                        .map(question -> changing(stored(worker, answered.answerForItsWorker(), keySettledBy(answered, question), actor), actor)));
    }

    private Optional<StoredSteer> carriedToTheDeliverySentBack(Decision answered, Actor actor) {
        if (!CriteriaNotMet.sendsItsTaskBack(answered) || !tasks.get(answered.task()).stage().isMergeable()) {
            return Optional.empty();
        }
        handovers.changed(answered.task(), ChangeCause.CRITERIA_NOT_MET, actor, clock.now());
        return storedForItsWorker(answered.task(), ChangeCause.CRITERIA_NOT_MET.sentence(), doneAgainWithTheCriteriaAfter(answered), actor);
    }

    private boolean firstSteerFor(TaskId task, BaseBranch target, String targetCommit, Instant at) {
        if (baseMoves.steered(task, target, targetCommit)) {
            return false;
        }
        baseMoves.record(task, target, targetCommit, at);
        return true;
    }

    private Optional<StoredSteer> handedBack(TaskId task, ChangeCause cause, Actor actor, Instant at) {
        if (!handovers.changed(task, cause, actor, at)) {
            return Optional.empty();
        }
        return storedForItsWorker(task, cause.sentence(), doneAgainAfter(cause), actor);
    }

    private Optional<StoredSteer> storedForItsWorker(TaskId task, String why, String body, Actor actor) {
        Optional<StoredSteer> stored = workers.latestOf(task).filter(worker -> !worker.isRetired()).map(worker -> stored(worker, body, null, actor));
        if (stored.isEmpty() && primaryTasks.holds(task)) {
            toldThePrimary(task, why);
        }
        return stored;
    }

    private void toldThePrimary(TaskId task, String why) {
        events.record(new PrimaryTaskChanging(task, why), Actor.CORE, clock.now());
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

    private static String doneAgainWithTheCriteriaAfter(Decision answered) {
        return answered.answerForItsWorker() + "\nYour task is changing again because " + ChangeCause.CRITERIA_NOT_MET.sentence() + ". Do what the answer asks,"
                + " bring the account of the criteria in your delivery note up to date, and report done again with edi status done.";
    }

    private static String mergedInto(MergeRequestView merged) {
        return ChangeCause.BASE_MOVED.sentence() + ": " + merged.address() + " was merged into " + merged.targetBranch();
    }

    private static String catchUpWithTheBaseAfter(String why, MergeRequestView merged, WorkKey key) {
        return "Your task is changing again because " + why + ". " + catchingUpWithTheBase(merged.targetBranch(), key) + " re-run your pipeline, and once"
                + " your request holds, report done again with edi status done.";
    }

    private static String movedTo(BaseBranch target, String targetCommit) {
        return ChangeCause.BASE_MOVED.sentence() + ": origin/" + target + " moved to " + targetCommit;
    }

    private static String catchUpWithTheTarget(String why, BaseBranch target, WorkKey key) {
        return "Your task is changing again because " + why + ", which the head you validated does not hold. " + catchingUpWithTheBase("origin/" + target, key)
                + " validate again with edi validate, and once your request holds, report done again with edi status done.";
    }

    private static String checksFailingOn(MergeRequestAddress request, String head) {
        return "the checks of " + request + " fail at " + head;
    }

    private static String fixTheChecksAfter(String why) {
        return "Your task is changing again because " + why + ", the head you validated. Read their failed log with edi forge failed-log and fix them with a commit on top, never"
                + " by rewriting history, then validate again with edi validate, and once your request holds, report done again with edi status done.";
    }

    private static String validateAgainAfter(String why) {
        return "Your request is not ready for review yet. " + why + " Once your request holds, report done again with edi status done.";
    }

    private static String catchingUpWithTheBase(String target, WorkKey key) {
        return "Merge " + target + " into your branch with a merge commit whose subject starts with " + key + ", never a rebase, then";
    }

    public record Steered(InboxMessage message, Worker worker, SteerDelivery delivery) {
    }

    public record StoredSteer(InboxMessage message, Worker worker) {
    }
}
