package io.github.ythibos.edi.application.fleet;

import static java.util.function.Predicate.not;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.adapter.store.PipelineRunStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionsOfATask;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.PipelineRun;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.task.Wait;
import io.github.ythibos.edi.domain.worker.Worker;

@Service
public class FleetSnapshotQuery {

    private static final Duration LANDED_RECENTLY = Duration.ofDays(7);

    private final TaskStore tasks;
    private final DecisionStore decisions;
    private final WorkerStore workers;
    private final PipelineRunStore pipelineRuns;
    private final DeliveryStore deliveries;
    private final InboxStore inbox;
    private final BoardStore boards;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public FleetSnapshotQuery(TaskStore tasks, DecisionStore decisions, WorkerStore workers, PipelineRunStore pipelineRuns, DeliveryStore deliveries,
            InboxStore inbox, BoardStore boards, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.decisions = decisions;
        this.workers = workers;
        this.pipelineRuns = pipelineRuns;
        this.deliveries = deliveries;
        this.inbox = inbox;
        this.boards = boards;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public FleetSnapshot snapshot() {
        return transaction.execute(_ -> {
            Instant now = clock.now();
            List<Task> inFlight = tasks.inState(TaskState.IN_FLIGHT);
            List<Task> queued = tasks.inState(TaskState.QUEUED);
            List<Decision> openDecisions = decisions.open();
            List<Task> openWork = Stream.concat(inFlight.stream(), queued.stream()).toList();
            List<HandedOverRequest> handedOver = handedOverRequestsAmong(inFlight);
            return new FleetSnapshot(waitingOnTheCaptain(openDecisions, inFlight, handedOver, now), dealtWith(), ongoing(unheld(inFlight)),
                    stillChangingAmong(handedOver), parkedAmong(openWork, openDecisions), unheld(queued), landedSince(now.minus(LANDED_RECENTLY)));
        });
    }

    private WaitingOnTheCaptain waitingOnTheCaptain(List<Decision> openDecisions, List<Task> inFlight, List<HandedOverRequest> handedOver, Instant now) {
        List<OpenDecision> open = decisionsOf(openDecisions);
        List<WaitingBoard> waitingBoards = waitingBoards(open);
        return new WaitingOnTheCaptain(boundToNoWaitingBoard(open, waitingBoards), waitingBoards, readyForReviewAmong(handedOver),
                questionsOfWorkersAmong(inFlight, now), changingAgainAmong(handedOver));
    }

    private DealtWith dealtWith() {
        return new DealtWith(
                decisions.answeredAwaitingTheirTick().stream().map(decision -> new DealtWith.Answered(decision, tasks.get(decision.task()))).toList(),
                boards.dealtWithAwaitingTheirTick().stream().map(board -> new DealtWith.SettledBoard(board, tasks.get(board.task()))).toList(),
                deliveries.settledAwaitingTheirTick().stream().map(delivery -> new DealtWith.SettledRequest(tasks.get(delivery.task()), delivery))
                        .toList());
    }

    private List<WorkerQuestion> questionsOfWorkersAmong(List<Task> inFlight, Instant now) {
        return inFlight.stream()
                .flatMap(task -> workers.latestOf(task.id()).filter(not(Worker::isRetired)).filter(Worker::waitsOnThePrimary)
                        .filter(not(this::questionSettledByASteer))
                        .map(worker -> new WorkerQuestion(task, worker, Duration.between(worker.lastStatus().at(), now), isEscalated(worker))).stream())
                .toList();
    }

    private boolean questionSettledByASteer(Worker worker) {
        return worker.openQuestion().filter(question -> question.isResolvedByOneOf(inbox.resolvingOf(question.task()))).isPresent();
    }

    private boolean isEscalated(Worker worker) {
        return worker.openQuestion().filter(question -> decisionsRaisedOn(question.task()).escalates(question)).isPresent();
    }

    private DecisionsOfATask decisionsRaisedOn(TaskId task) {
        return new DecisionsOfATask(decisions.everyOneOfTask(task), events.firstRaisesOn(task));
    }

    private List<OpenDecision> decisionsOf(List<Decision> openDecisions) {
        return openDecisions.stream().map(this::openDecision).toList();
    }

    private OpenDecision openDecision(Decision decision) {
        Task task = tasks.get(decision.task());
        return new OpenDecision(decision, task, stopsItsWorker(decision, task));
    }

    private boolean stopsItsWorker(Decision decision, Task task) {
        return isInFlightAndHeldBy(decision, task)
                || workers.latestOf(task.id()).flatMap(Worker::openQuestion).filter(question -> decisionsRaisedOn(task.id()).isTheOneRaisedFor(decision, question))
                        .isPresent();
    }

    private static boolean isInFlightAndHeldBy(Decision decision, Task task) {
        return task.state() == TaskState.IN_FLIGHT && task.holds().openDecisions().contains(decision.number());
    }

    private List<WaitingBoard> waitingBoards(List<OpenDecision> open) {
        return boards.listening().stream()
                .map(board -> new WaitingBoard(board, tasks.get(board.task()), boundBy(board, open)))
                .filter(WaitingBoard::waitsOnTheCaptain)
                .toList();
    }

    private static List<OpenDecision> boundBy(Board board, List<OpenDecision> open) {
        return open.stream().filter(decision -> board.bound().contains(decision.decision().number())).toList();
    }

    private List<HandedOverRequest> handedOverRequestsAmong(List<Task> inFlight) {
        return inFlight.stream()
                .flatMap(task -> handedOverRequestOf(task, doneStands(task)).stream())
                .toList();
    }

    private boolean doneStands(Task task) {
        return workers.latestOf(task.id()).filter(Worker::hadItsDoneAccepted).isPresent();
    }

    private Optional<HandedOverRequest> handedOverRequestOf(Task task, boolean doneStands) {
        return deliveries.of(task.id())
                .filter(Delivery::isOpen)
                .filter(_ -> hadADoneAccepted(task, doneStands))
                .map(delivery -> new HandedOverRequest(task, delivery, doneStands, pipelineStillChanging(task, delivery),
                        unacknowledgedSteersOf(task)));
    }

    private boolean hadADoneAccepted(Task task, boolean doneStands) {
        return doneStands || events.hadADoneAccepted(task.id());
    }

    private PipelineRun pipelineStillChanging(Task task, Delivery delivery) {
        return pipelineRuns.latestOf(task.id()).filter(run -> run.stillChanges(delivery)).orElse(null);
    }

    private List<Integer> unacknowledgedSteersOf(Task task) {
        return inbox.unacknowledgedOf(task.id()).stream().map(InboxMessage::number).toList();
    }

    private static List<OpenDecision> boundToNoWaitingBoard(List<OpenDecision> open, List<WaitingBoard> waitingBoards) {
        return open.stream().filter(decision -> waitingBoards.stream().noneMatch(board -> board.decisions().contains(decision))).toList();
    }

    private static List<ReadyForReview> readyForReviewAmong(List<HandedOverRequest> handedOver) {
        return handedOver.stream().filter(HandedOverRequest::isSettled).map(HandedOverRequest::readyForReview).toList();
    }

    private static List<ChangingRequest> changingAgainAmong(List<HandedOverRequest> handedOver) {
        return stillChangingAmong(handedOver).stream().filter(ChangingRequest::wasMarkedReady).toList();
    }

    private static List<ChangingRequest> stillChangingAmong(List<HandedOverRequest> handedOver) {
        return handedOver.stream().filter(not(HandedOverRequest::isSettled)).map(HandedOverRequest::stillChanging).toList();
    }

    private static List<Task> unheld(List<Task> work) {
        return work.stream().filter(not(Task::isHeld)).toList();
    }

    private List<OngoingTask> ongoing(List<Task> inFlight) {
        return inFlight.stream()
                .map(task -> new OngoingTask(task, workers.latestOf(task.id()).orElse(null), pipelineRuns.latestOf(task.id()).orElse(null),
                        deliveries.of(task.id()).orElse(null)))
                .toList();
    }

    private List<LandedTask> landedSince(Instant since) {
        return tasks.closedSince(TaskState.DONE, since).stream()
                .filter(FleetSnapshotQuery::isWork)
                .map(task -> new LandedTask(task, deliveries.of(task.id()).orElse(null)))
                .toList();
    }

    private static boolean isWork(Task task) {
        return task.intake().kind() != TaskKind.CAPTAIN;
    }

    private List<ParkedTask> parkedAmong(List<Task> openWork, List<Decision> openDecisions) {
        return openWork.stream()
                .filter(Task::isHeld)
                .map(task -> parked(task, firstOpenDecisionOf(task, openDecisions)))
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<ParkedTask> parked(Task heldTask, Decision openDecision) {
        List<Task> blockers = unresolvedBlockersOf(heldTask);
        if (waitsOnlyForItsDecisions(heldTask, blockers)) {
            return Optional.empty();
        }
        return Optional.of(new ParkedTask(heldTask, openDecision, blockers));
    }

    private static Decision firstOpenDecisionOf(Task task, List<Decision> openDecisions) {
        return openDecisions.stream().filter(decision -> decision.task().equals(task.id())).findFirst().orElse(null);
    }

    private List<Task> unresolvedBlockersOf(Task task) {
        return tasks.waitsOf(task).stream()
                .filter(not(Wait::isMet))
                .map(wait -> tasks.get(wait.task()))
                .toList();
    }

    private static boolean waitsOnlyForItsDecisions(Task heldTask, List<Task> unresolvedBlockers) {
        return heldTask.holds().holdsOnlyOpenDecisions() && unresolvedBlockers.isEmpty();
    }

    private record HandedOverRequest(Task task, Delivery delivery, boolean doneStands, PipelineRun changingPipeline, List<Integer> unacknowledgedSteers) {

        boolean isSettled() {
            return doneStands && !delivery.draft() && changingPipeline == null && !delivery.checksFailed() && !delivery.textRefused()
                    && unacknowledgedSteers.isEmpty();
        }

        ReadyForReview readyForReview() {
            return new ReadyForReview(task, delivery);
        }

        ChangingRequest stillChanging() {
            return new ChangingRequest(task, delivery, !doneStands, changingPipeline, unacknowledgedSteers);
        }
    }
}
