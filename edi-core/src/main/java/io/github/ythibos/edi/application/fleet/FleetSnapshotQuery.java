package io.github.ythibos.edi.application.fleet;

import static java.util.function.Predicate.not;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.InboxStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.delivery.RunsOfRecord;
import io.github.ythibos.edi.application.delivery.StepsAfterLanding;
import io.github.ythibos.edi.application.plan.PlanQuery;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.ticket.TicketsQuery;
import io.github.ythibos.edi.application.update.UpdateWorthQuery;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionsOfATask;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.OpenAsk;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.event.DomainEvent.CleanupRefused;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.task.Wait;
import io.github.ythibos.edi.domain.ticket.BoxesOfSteps;
import io.github.ythibos.edi.domain.update.UpdateWorth;
import io.github.ythibos.edi.domain.worker.Worker;

@Service
public class FleetSnapshotQuery {

    private static final Duration LANDED_RECENTLY = Duration.ofDays(7);
    private static final Set<TaskStage> COMING_BACK = EnumSet.of(TaskStage.DELIVERED, TaskStage.CHANGING);
    private static final Set<TaskStage> CLEANING_UP = EnumSet.of(TaskStage.MERGED, TaskStage.LANDED);

    private final TaskStore tasks;
    private final DecisionStore decisions;
    private final WorkerStore workers;
    private final RunsOfRecord runsOfRecord;
    private final DeliveryStore deliveries;
    private final InboxStore inbox;
    private final BoardStore boards;
    private final EventLog events;
    private final DeliveryNotesQuery notes;
    private final StepsAfterLanding stepsAfterLanding;
    private final PlanQuery plans;
    private final TicketsQuery tickets;
    private final UpdateWorthQuery updates;
    private final ProjectRegistry registry;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public FleetSnapshotQuery(TaskStore tasks, DecisionStore decisions, WorkerStore workers, RunsOfRecord runsOfRecord, DeliveryStore deliveries,
            InboxStore inbox, BoardStore boards, EventLog events, DeliveryNotesQuery notes, StepsAfterLanding stepsAfterLanding, PlanQuery plans,
            TicketsQuery tickets, ProjectRegistry registry, UpdateWorthQuery updates, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.decisions = decisions;
        this.workers = workers;
        this.runsOfRecord = runsOfRecord;
        this.deliveries = deliveries;
        this.inbox = inbox;
        this.boards = boards;
        this.events = events;
        this.notes = notes;
        this.stepsAfterLanding = stepsAfterLanding;
        this.plans = plans;
        this.tickets = tickets;
        this.updates = updates;
        this.registry = registry;
        this.clock = clock;
        this.transaction = transaction;
    }

    public FleetSnapshot snapshot() {
        UpdateWorth update = updates.update();
        return transaction.execute(_ -> {
            Instant now = clock.now();
            List<Task> inFlight = tasks.inState(TaskState.IN_FLIGHT);
            List<Task> queued = tasks.inState(TaskState.QUEUED);
            List<Decision> openDecisions = decisions.open();
            List<Task> openWork = Stream.concat(inFlight.stream(), queued.stream()).toList();
            List<ChangingRequest> changing = changingAmong(inFlight);
            List<ReadyForReview> reviews = readyForReviewAmong(inFlight);
            List<Task> unheldInFlight = unheld(inFlight);
            List<StepsOfALanding> landings = stepsAfterLanding.landings();
            return new FleetSnapshot(waitingOnTheCaptain(openDecisions, inFlight, boxesOfSteps(landings, openWork), asksIn(landings), reviews, now),
                    ongoingAmong(unheldInFlight, changing), changing, finishingAmong(unheldInFlight), parkedAmong(openWork, openDecisions), unheld(queued),
                    landedSince(now.minus(LANDED_RECENTLY)), plans.underway(), now, lastMovesOf(inFlight),
                    stepsCheckedAmong(landings), update);
        });
    }

    private Map<TaskId, Instant> lastMovesOf(List<Task> inFlight) {
        return inFlight.stream().collect(Collectors.toMap(Task::id, this::lastMoveOf));
    }

    private Instant lastMoveOf(Task task) {
        Instant staged = events.stagesOf(task.id()).stream().map(StageReached::at).max(Comparator.naturalOrder()).orElse(task.created());
        return workers.latestOf(task.id()).filter(not(Worker::isRetired)).map(Worker::quietSince).filter(staged::isBefore).orElse(staged);
    }

    private List<ChangingRequest> changingAmong(List<Task> inFlight) {
        return inFlight.stream()
                .filter(task -> COMING_BACK.contains(task.stage()))
                .flatMap(task -> openRequestOf(task).map(delivery -> changing(task, delivery)).stream())
                .toList();
    }

    private Optional<Delivery> openRequestOf(Task task) {
        return deliveries.of(task.id()).filter(Delivery::isOpen);
    }

    private ChangingRequest changing(Task task, Delivery delivery) {
        return new ChangingRequest(task, delivery, whatMoved(task), runsOfRecord.latestOf(task.id()).orElse(null),
                registry.readableEntryOf(task.intake().projects().getFirst()), unacknowledgedSteersOf(task));
    }

    private String whatMoved(Task task) {
        return task.stage() == TaskStage.CHANGING ? events.stagesOf(task.id()).getLast().reason() : null;
    }

    private List<Integer> unacknowledgedSteersOf(Task task) {
        return inbox.unacknowledgedOf(task.id()).stream().map(InboxMessage::number).toList();
    }

    private WaitingOnTheCaptain waitingOnTheCaptain(List<Decision> openDecisions, List<Task> inFlight, BoxesOfSteps boxes, List<AskWaiting> asks,
            List<ReadyForReview> reviews, Instant now) {
        List<OpenDecision> open = decisionsOf(openDecisions);
        List<WaitingBoard> waitingBoards = waitingBoards(open);
        return new WaitingOnTheCaptain(boundToNoWaitingBoard(open, waitingBoards), waitingBoards, reviews, questionsOfWorkersAmong(inFlight, now),
                mergedDeliveriesIn(boxes), boxes.tickets().stream().map(TicketWaiting::new).toList(), boxes.quietTickets().stream().map(TicketWaiting::new).toList(),
                asks, errorStoppedAmong(inFlight, now));
    }

    private List<AskWaiting> asksIn(List<StepsOfALanding> landings) {
        return landings.stream()
                .flatMap(landing -> landing.openAsks().stream().filter(OpenAsk::waitsOnTheCaptain).map(ask -> new AskWaiting(tasks.get(landing.task()), ask, landing.goodToKnow())))
                .toList();
    }

    private BoxesOfSteps boxesOfSteps(List<StepsOfALanding> landings, List<Task> openWork) {
        return BoxesOfSteps.of(landings, tickets.ticketsOf(seedsOfTickets(landings, openWork)));
    }

    private List<MergedDeliveryWaiting> mergedDeliveriesIn(BoxesOfSteps boxes) {
        return boxes.deliveries().stream().map(steps -> new MergedDeliveryWaiting(tasks.get(steps.task()), steps)).toList();
    }

    private List<Task> seedsOfTickets(List<StepsOfALanding> landings, List<Task> openWork) {
        return Stream.concat(landings.stream().filter(StepsOfALanding::waitsOnTheCaptain).map(landing -> tasks.get(landing.task())),
                openWork.stream().filter(task -> task.stage().isStillToBeMerged())).toList();
    }

    private List<ErrorStoppedWorker> errorStoppedAmong(List<Task> inFlight, Instant now) {
        return inFlight.stream()
                .flatMap(task -> workers.latestOf(task.id()).filter(Worker::isStoppedOnAnError)
                        .map(worker -> errorStopped(task, worker, now)).stream())
                .toList();
    }

    private static ErrorStoppedWorker errorStopped(Task task, Worker worker, Instant now) {
        Instant stoppedAt = worker.errorStop().endedAt();
        return new ErrorStoppedWorker(task, stoppedAt, Duration.between(stoppedAt, now));
    }

    private List<WorkerQuestion> questionsOfWorkersAmong(List<Task> inFlight, Instant now) {
        return inFlight.stream()
                .flatMap(task -> workers.latestOf(task.id()).filter(not(Worker::isRetired)).filter(Worker::waitsOnThePrimary)
                        .filter(not(this::questionSettledByASteer))
                        .map(worker -> new WorkerQuestion(task, worker, Duration.between(worker.lastStatus().at(), now))).stream())
                .toList();
    }

    private boolean questionSettledByASteer(Worker worker) {
        return worker.openQuestion().filter(question -> question.isResolvedByOneOf(inbox.resolvingOf(question.task()))).isPresent();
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

    private DecisionsOfATask decisionsRaisedOn(TaskId task) {
        return new DecisionsOfATask(decisions.everyOneOfTask(task), events.firstRaisesOn(task));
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

    private static List<OpenDecision> boundToNoWaitingBoard(List<OpenDecision> open, List<WaitingBoard> waitingBoards) {
        return open.stream().filter(decision -> waitingBoards.stream().noneMatch(board -> board.decisions().contains(decision))).toList();
    }

    private List<ReadyForReview> readyForReviewAmong(List<Task> inFlight) {
        return inFlight.stream()
                .filter(task -> task.stage() == TaskStage.READY)
                .flatMap(task -> openRequestOf(task).map(delivery -> new ReadyForReview(task, delivery, stepsAfterLandingOf(task))).stream())
                .toList();
    }

    private int stepsAfterLandingOf(Task task) {
        return notes.noteOf(task.id()).stepsForTheCaptain().size();
    }

    private static List<Task> unheld(List<Task> work) {
        return work.stream().filter(not(Task::isHeld)).toList();
    }

    private List<OngoingTask> ongoingAmong(List<Task> inFlight, List<ChangingRequest> changing) {
        return inFlight.stream()
                .filter(task -> isUnderway(task, changing))
                .map(task -> new OngoingTask(task, workers.latestOf(task.id()).orElse(null), runsOfRecord.latestOf(task.id()).orElse(null),
                        deliveries.of(task.id()).orElse(null), whatMoved(task)))
                .toList();
    }

    private static boolean isUnderway(Task task, List<ChangingRequest> changing) {
        return task.stage().isOngoing() || isAShipComingBack(task, changing);
    }

    private static boolean isAShipComingBack(Task task, List<ChangingRequest> changing) {
        return isAHandedOverShip(task) && ChangingRequest.comingBackOf(task.id(), changing).isPresent();
    }

    private static boolean isAHandedOverShip(Task task) {
        return task.stage().isHandedOver() && !isAScout(task);
    }

    private static boolean isAScout(Task task) {
        return task.intake().kind() == TaskKind.SCOUT;
    }

    private List<FinishingTask> finishingAmong(List<Task> inFlight) {
        return inFlight.stream()
                .filter(this::isFinishing)
                .map(this::finishing)
                .toList();
    }

    private boolean isFinishing(Task task) {
        return hasItsReportReady(task) || wasHandedOverWithoutAnOpenRequest(task) || CLEANING_UP.contains(task.stage());
    }

    private static boolean hasItsReportReady(Task task) {
        return task.stage() == TaskStage.DELIVERED && isAScout(task);
    }

    private boolean wasHandedOverWithoutAnOpenRequest(Task task) {
        return isAHandedOverShip(task) && openRequestOf(task).isEmpty();
    }

    private FinishingTask finishing(Task task) {
        return new FinishingTask(task, deliveries.of(task.id()).orElse(null), commitsNotLandedOf(task), cleanupFindingsOf(task));
    }

    private List<BranchCommit> commitsNotLandedOf(Task task) {
        return task.stage() == TaskStage.MERGED ? events.commitsAfterTheMergedHeadOf(task.id()) : List.of();
    }

    private List<String> cleanupFindingsOf(Task task) {
        return events.latestCleanupRefusalOf(task.id()).map(CleanupRefused::findings).orElse(List.of());
    }

    private List<LandedTask> landedSince(Instant since) {
        return tasks.closedSince(TaskState.DONE, since).stream()
                .filter(FleetSnapshotQuery::isWork)
                .map(task -> new LandedTask(task, deliveries.of(task.id()).orElse(null)))
                .toList();
    }

    private static int stepsCheckedAmong(List<StepsOfALanding> landings) {
        return landings.stream().mapToInt(landing -> landing.stepsTickedOnEvidence().size()).sum();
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
}
