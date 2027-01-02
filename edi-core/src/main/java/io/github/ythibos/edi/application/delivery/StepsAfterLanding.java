package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.ticket.TicketsQuery;
import io.github.ythibos.edi.application.update.UpdateWorthQuery;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.OpenAsk;
import io.github.ythibos.edi.domain.delivery.OpenCheck;
import io.github.ythibos.edi.domain.delivery.RecordedStepEvent;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepStanding;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.ticket.StepsOfATicket;
import io.github.ythibos.edi.domain.ticket.Ticket;
import io.github.ythibos.edi.domain.update.UpdateWorth;

@Service
public class StepsAfterLanding {

    private final EventLog events;
    private final TaskStore tasks;
    private final TicketsQuery tickets;
    private final UpdateWorthQuery updates;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public StepsAfterLanding(EventLog events, TaskStore tasks, TicketsQuery tickets, UpdateWorthQuery updates,
            Clock clock, TransactionTemplate transaction) {
        this.events = events;
        this.tasks = tasks;
        this.tickets = tickets;
        this.updates = updates;
        this.clock = clock;
        this.transaction = transaction;
    }

    public List<StepAfterLanding> open() {
        return transaction.execute(_ -> StepAfterLanding.openAmong(events.stepEventsAfterMerges()));
    }

    public List<StepAfterLanding> openForTheCaptain() {
        return landings().stream().flatMap(landing -> landing.openForTheCaptain().stream()).toList();
    }

    public List<StepsOfALanding> landings() {
        List<StepsOfALanding> landings = transaction.execute(_ -> StepsOfALanding.amongRecorded(events.recordedStepEventsAfterMerges()));
        UpdateWorth notInstalled = awaitingTheInstall(landings.stream().filter(StepsOfALanding::hasAnOpenLook).map(StepsOfALanding::task).toList());
        return landings.stream().map(landing -> notInstalled.lacks(landing.task()) ? landing.withLooksHeldBack() : landing).toList();
    }

    public List<StepAfterLanding> openOf(TaskId task) {
        return open().stream().filter(step -> step.task().equals(task)).toList();
    }

    public List<StepAfterLanding> openForTheCaptainOf(TaskId task) {
        return openForTheCaptain().stream().filter(step -> step.task().equals(task)).toList();
    }

    public List<StepAfterLanding> onTheCaptainsListOf(TaskId task) {
        updates.judgeWhatTheInstalledBuildHolds();
        return transaction.execute(_ -> besideAWaitingWalkThrough(task));
    }

    private List<StepAfterLanding> inTheEntryOf(TaskId task) {
        return besideAWaitingWalkThrough(task).stream().filter(step -> !step.asksForTheCaptainsWord()).toList();
    }

    private List<StepAfterLanding> besideAWaitingWalkThrough(TaskId task) {
        List<StepAfterLanding> open = openForTheCaptainOf(task);
        List<StepAfterLanding> waiting = open.isEmpty() ? List.of() : waitingWalkThroughWith(task).map(StepsOfATicket::openStops).orElse(List.of());
        return open.stream().filter(step -> !waiting.contains(step)).toList();
    }

    private Optional<StepsOfATicket> waitingWalkThroughWith(TaskId task) {
        return stepsOfTheTicketWith(task).filter(StepsOfATicket::walkThroughWaits);
    }

    private Optional<StepsOfATicket> stepsOfTheTicketWith(TaskId task) {
        return ticketOf(tasks.get(task)).filter(Ticket::gathersSeveralSlices).map(ticket -> new StepsOfATicket(ticket, landings()));
    }

    public List<StepAfterLanding> openForThePrimaryOf(TaskId task) {
        return landings().stream().filter(landing -> landing.task().equals(task)).flatMap(landing -> landing.openForThePrimary().stream()).toList();
    }

    public List<OpenCheck> openChecks() {
        return landings().stream().flatMap(landing -> landing.openChecks().stream()).toList();
    }

    public List<OpenAsk> asksToCarryOut() {
        return openAsks().filter(OpenAsk::isToBeCarriedOut).toList();
    }

    OpenAsk openAskNamed(CallKey.OfAStep call) {
        requireOpen(call.task(), call.number());
        return openAsk(call)
                .orElseThrow(() -> new Refusal(Rule.STEPS_AFTER_LANDING, call + " does not ask for the captain's word, so it takes no answer."));
    }

    Optional<OpenAsk> openAsk(CallKey.OfAStep call) {
        return openAsks().filter(ask -> ask.step().call().equals(call)).findFirst();
    }

    private Stream<OpenAsk> openAsks() {
        return landings().stream().flatMap(landing -> landing.openAsks().stream());
    }

    public Optional<StepsOfATicket> ticketWaitingOnTheCaptainWith(TaskId task) {
        return ticketGatheringSlicesWith(task).filter(StepsOfATicket::waitsOnTheCaptain);
    }

    private Optional<StepsOfATicket> ticketGatheringSlicesWith(TaskId task) {
        updates.judgeWhatTheInstalledBuildHolds();
        return transaction.execute(_ -> stepsOfTheTicketWith(task));
    }

    public List<StepAfterLanding> openBesideTheWalkThroughOf(TaskId task) {
        return transaction.execute(_ -> {
            Set<TaskId> beside = tasksBeside(tasks.get(task));
            List<StepAfterLanding> walkThrough = openStopsBeside(task);
            return open().stream().filter(step -> beside.contains(step.task()) && !walkThrough.contains(step)).toList();
        });
    }

    public List<StepAfterLanding> openStopsBeside(TaskId task) {
        return transaction.execute(_ -> {
            Set<TaskId> slices = otherSlicesOfTheTicketOf(tasks.get(task));
            return open().stream().filter(step -> slices.contains(step.task()) && step.isAStop()).toList();
        });
    }

    List<StepAfterLanding> stopsTickedBesideSince(TaskId task, Instant moment) {
        return stopsBesideSince(task, moment, StepsOfALanding::tickedStops);
    }

    List<StepAfterLanding> stopsReplacedBesideSince(TaskId task, Instant moment) {
        return stopsBesideSince(task, moment, StepsOfALanding::replacedStops);
    }

    private List<StepAfterLanding> stopsBesideSince(TaskId task, Instant moment, Function<StepsOfALanding, List<StepAfterLanding>> sought) {
        Set<TaskId> slices = otherSlicesOfTheTicketOf(tasks.get(task));
        List<RecordedStepEvent> recorded = events.recordedStepEventsAfterMerges();
        List<StepAfterLanding> before = stopsIn(recorded.stream().filter(event -> event.at().isBefore(moment)), sought);
        return stopsIn(recorded.stream(), sought).stream().filter(stop -> slices.contains(stop.task()) && !before.contains(stop)).toList();
    }

    private static List<StepAfterLanding> stopsIn(Stream<RecordedStepEvent> recorded, Function<StepsOfALanding, List<StepAfterLanding>> sought) {
        return StepsOfALanding.amongEvents(recorded.map(RecordedStepEvent::event).toList()).stream().flatMap(landing -> sought.apply(landing).stream()).toList();
    }

    private UpdateWorth awaitingTheInstall(List<TaskId> tasksWithALook) {
        return TransactionSynchronizationManager.isActualTransactionActive() ? updates.lackingAsJudged(tasksWithALook) : updates.lackingOf(tasksWithALook);
    }

    private Set<TaskId> otherSlicesOfTheTicketOf(Task task) {
        return isOnAnEvergreenKey(task) ? Set.of() : othersAmong(ticketOf(task).stream().flatMap(ticket -> ticket.slices().stream()), task);
    }

    private Set<TaskId> tasksBeside(Task task) {
        return isOnAnEvergreenKey(task) ? otherShipsOnTheKeyOf(task) : otherShipsOfTheTicketOf(task);
    }

    private boolean isOnAnEvergreenKey(Task task) {
        return Optional.ofNullable(task.intake().workKey()).filter(tickets::isEvergreen).isPresent();
    }

    private Set<TaskId> otherShipsOnTheKeyOf(Task task) {
        return othersAmong(tasks.keyedOn(task.intake().workKey()).stream().filter(StepsAfterLanding::isAShipStillCounted), task);
    }

    private static boolean isAShipStillCounted(Task task) {
        return task.intake().kind() == TaskKind.SHIP && task.stage() != TaskStage.DROPPED;
    }

    private Set<TaskId> otherShipsOfTheTicketOf(Task task) {
        return othersAmong(ticketOf(task).stream().flatMap(ticket -> ticket.shipsOfEveryRound().stream()), task);
    }

    private static Set<TaskId> othersAmong(Stream<Task> ships, Task task) {
        return ships.map(Task::id).filter(ship -> !ship.equals(task.id())).collect(Collectors.toSet());
    }

    private Optional<Ticket> ticketOf(Task task) {
        return tickets.ticketsOf(List.of(task)).stream().filter(ticket -> ticket.holds(task.id())).findFirst();
    }

    StepStanding standingOf(StepAfterLanding step) {
        return standingOf(new CallKey.OfAStep(step.task(), step.number()));
    }

    StepStanding standingOf(CallKey.OfAStep call) {
        return landings().stream().filter(landing -> landing.task().equals(call.task()))
                .flatMap(landing -> landing.steps().stream().filter(step -> step.number() == call.number()).map(landing::standingOf))
                .findFirst()
                .orElseThrow(() -> new Refusal(Rule.STEPS_AFTER_LANDING, call.task() + " lists no step " + call.number() + " after its merge."));
    }

    void requireOpen(TaskId task, int number) {
        List<StepAfterLanding> open = openOf(task);
        if (open.stream().noneMatch(candidate -> candidate.number() == number)) {
            throw new Refusal(Rule.STEPS_AFTER_LANDING, noOpenStep(task, number, open));
        }
    }

    public void close(TaskId task, int number, String verbatim, Actor actor) {
        transaction.executeWithoutResult(_ -> {
            refuseACheckOfThePrimary(task, number);
            refuseAnActOnHisWord(new CallKey.OfAStep(task, number));
            requireOpen(task, number);
            events.record(new StepAfterLandingClosed(task, number, verbatim), actor, clock.now());
        });
    }

    private void refuseACheckOfThePrimary(TaskId task, int number) {
        openForThePrimaryOf(task).stream().filter(step -> step.number() == number).findFirst().ifPresent(check -> {
            throw new Refusal(Rule.STEPS_AFTER_LANDING, check.call() + " is a check of the primary's, so only edi step checked " + check.call()
                    + " with its evidence ticks it.");
        });
    }

    private void refuseAnActOnHisWord(CallKey.OfAStep call) {
        openAsk(call).filter(OpenAsk::isToBeCarriedOut).ifPresent(ask -> {
            throw new Refusal(Rule.STEPS_AFTER_LANDING, "The captain said do it to " + call + ", so it is the primary's to do and no tick closes it: edi step checked "
                    + call + " closes it with its evidence, and edi step not-checked " + call + " brings the ask back when the act could not be done.");
        });
    }

    public void closeEveryOpenStep(TaskId task, String verbatim, Actor actor) {
        requireTheInstalledBuildJudgedFor(List.of(task));
        transaction.executeWithoutResult(_ -> {
            List<StepAfterLanding> open = inTheEntryOf(task);
            if (open.isEmpty()) {
                throw new Refusal(Rule.STEPS_AFTER_LANDING, nothingToTickOf(task));
            }
            Instant now = clock.now();
            open.forEach(step -> events.record(new StepAfterLandingClosed(task, step.number(), verbatim), actor, now));
        });
    }

    private String nothingToTickOf(TaskId task) {
        return openForTheCaptainOf(task).isEmpty() ? noOpenStep(task)
                : waitingWalkThroughWith(task).map(StepsAfterLanding::walkThroughStillWaits).orElseGet(() -> onlyAsksOf(task));
    }

    private String onlyAsksOf(TaskId task) {
        return task + " holds only asks for the captain's word, each answered on the sitrep page or ticked on its own: "
                + openForTheCaptainOf(task).stream().map(ask -> ask.call().toString()).collect(Collectors.joining(", ")) + ".";
    }

    public void closeEveryOpenStepOfTheTicket(WorkKey key, String verbatim, Actor actor) {
        requireTheInstalledBuildJudgedFor(slicesOfTheTicket(key));
        transaction.executeWithoutResult(_ -> {
            refuseAnEvergreenKey(key);
            Optional<StepsOfATicket> box = tickets.ticket(key).map(ticket -> new StepsOfATicket(ticket, landings()));
            List<StepAfterLanding> open = box.map(StepsOfATicket::openOnTheList).orElse(List.of());
            if (open.isEmpty()) {
                throw new Refusal(Rule.STEPS_AFTER_LANDING, box.filter(StepsOfATicket::walkThroughWaits).map(StepsAfterLanding::walkThroughStillWaits)
                        .orElse(key + " has no step after the merge waiting on the captain in its entry; an ask for his word is ticked on its own."));
            }
            Instant now = clock.now();
            open.forEach(step -> events.record(new StepAfterLandingClosed(step.task(), step.number(), verbatim), actor, now));
        });
    }

    private void requireTheInstalledBuildJudgedFor(List<TaskId> tasksToClose) {
        if (!updates.canJudgeWhatTheInstalledBuildHoldsOf(tasksToClose)) {
            throw new Refusal(Rule.STEPS_AFTER_LANDING, "The installed build cannot be read, so a look that waits for it might be closed unseen; tick again once it can be read.");
        }
    }

    private List<TaskId> slicesOfTheTicket(WorkKey key) {
        return transaction.execute(_ -> tickets.ticket(key).stream().flatMap(ticket -> ticket.slices().stream()).map(Task::id).toList());
    }

    private void refuseAnEvergreenKey(WorkKey key) {
        if (tickets.isEvergreen(key)) {
            throw new Refusal(Rule.STEPS_AFTER_LANDING, key + " is an evergreen key, so its deliveries form no ticket; tick them one by one with steps:<task>.");
        }
    }

    private static String walkThroughStillWaits(StepsOfATicket steps) {
        return "The walk-through of " + steps.ticket().key() + " waits while a slice of it is at work, so tick each stop he walked already on its own: "
                + steps.openStops().stream().map(stop -> stop.call().toString()).collect(Collectors.joining(", ")) + ".";
    }

    private static String noOpenStep(TaskId task, int number, List<StepAfterLanding> open) {
        return open.isEmpty() ? noOpenStep(task) : task + " has no open step " + number + "; its open steps are " + numbersOf(open) + ".";
    }

    private static String noOpenStep(TaskId task) {
        return task + " has no step after the merge waiting on the captain.";
    }

    private static String numbersOf(List<StepAfterLanding> open) {
        return String.join(", ", open.stream().map(step -> String.valueOf(step.number())).toList());
    }
}
