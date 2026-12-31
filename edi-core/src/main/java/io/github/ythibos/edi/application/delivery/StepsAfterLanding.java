package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.ticket.TicketsQuery;
import io.github.ythibos.edi.application.update.UpdateWorthQuery;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.OpenCheck;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.StepStanding;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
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
    private final DeliveryNotesQuery notes;
    private final TaskStore tasks;
    private final TicketsQuery tickets;
    private final UpdateWorthQuery updates;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public StepsAfterLanding(EventLog events, DeliveryNotesQuery notes, TaskStore tasks, TicketsQuery tickets, UpdateWorthQuery updates,
            Clock clock, TransactionTemplate transaction) {
        this.events = events;
        this.notes = notes;
        this.tasks = tasks;
        this.tickets = tickets;
        this.updates = updates;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void listOnceMerged(TaskId task, MergeRequestAddress request, Actor actor, Instant at) {
        DeliveryNote note = notes.noteOf(task);
        List<WrittenStep> steps = stepsToList(note, task, request);
        if (!steps.isEmpty() || !note.goodToKnow().isEmpty()) {
            events.record(new StepsAfterLandingListed(task, steps, note.goodToKnow()), actor, at);
        }
    }

    private List<WrittenStep> stepsToList(DeliveryNote note, TaskId task, MergeRequestAddress request) {
        if (note.hasTheSectionAfterLanding() && !note.statesTheStepsAfterLanding()) {
            return List.of(WrittenStep.unmarked(unreadableNote(note, request)));
        }
        return note.stepsAfterLanding();
    }

    private static String unreadableNote(DeliveryNote note, MergeRequestAddress request) {
        return "The steps after the merge in the delivery note could not be read as a numbered list; read [the note's steps](#" + note.anchorOfTheSteps()
                + ") for [the request](" + request.url() + ").";
    }

    public List<StepAfterLanding> open() {
        return transaction.execute(_ -> StepAfterLanding.openAmong(events.stepEventsAfterMerges()));
    }

    public List<StepAfterLanding> openForTheCaptain() {
        return landings().stream().flatMap(landing -> landing.openForTheCaptain().stream()).toList();
    }

    public List<StepsOfALanding> landings() {
        List<StepsOfALanding> landings = transaction.execute(_ -> StepsOfALanding.amongEvents(events.stepEventsAfterMerges()));
        UpdateWorth notInstalled = awaitingTheInstall(landings.stream().filter(StepsOfALanding::hasAnOpenLook).map(StepsOfALanding::task).toList());
        return landings.stream().map(landing -> notInstalled.lacks(landing.task()) ? landing.withLooksHeldBack() : landing).toList();
    }

    public List<StepAfterLanding> openOf(TaskId task) {
        return open().stream().filter(step -> step.task().equals(task)).toList();
    }

    public List<StepAfterLanding> openForTheCaptainOf(TaskId task) {
        return openForTheCaptain().stream().filter(step -> step.task().equals(task)).toList();
    }

    public List<StepAfterLanding> openForThePrimaryOf(TaskId task) {
        return landings().stream().filter(landing -> landing.task().equals(task)).flatMap(landing -> landing.openForThePrimary().stream()).toList();
    }

    public List<OpenCheck> openChecks() {
        return landings().stream().flatMap(landing -> landing.openChecks().stream()).toList();
    }

    public Optional<StepsOfATicket> ticketWaitingOnTheCaptainWith(TaskId task) {
        updates.judgeWhatTheInstalledBuildHolds();
        return transaction.execute(_ -> ticketOf(tasks.get(task)).filter(Ticket::gathersSeveralSlices).map(ticket -> new StepsOfATicket(ticket, landings()))
                .filter(StepsOfATicket::waitsOnTheCaptain));
    }

    public List<StepAfterLanding> openBeside(TaskId task) {
        return transaction.execute(_ -> {
            Set<TaskId> beside = tasksBeside(tasks.get(task));
            return open().stream().filter(step -> beside.contains(step.task())).toList();
        });
    }

    public List<StepAfterLanding> openLooksOfItsTicketBeside(TaskId task) {
        return transaction.execute(_ -> {
            Set<TaskId> slices = otherSlicesOfTheTicketOf(tasks.get(task));
            return open().stream().filter(step -> slices.contains(step.task()) && step.written().kind() == StepKind.LOOK).toList();
        });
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

    public void closeEveryOpenStep(TaskId task, String verbatim, Actor actor) {
        requireTheInstalledBuildJudgedFor(List.of(task));
        transaction.executeWithoutResult(_ -> {
            List<StepAfterLanding> open = openForTheCaptainOf(task);
            if (open.isEmpty()) {
                throw new Refusal(Rule.STEPS_AFTER_LANDING, noOpenStep(task));
            }
            Instant now = clock.now();
            open.forEach(step -> events.record(new StepAfterLandingClosed(task, step.number(), verbatim), actor, now));
        });
    }

    public void closeEveryOpenStepOfTheTicket(WorkKey key, String verbatim, Actor actor) {
        requireTheInstalledBuildJudgedFor(slicesOfTheTicket(key));
        transaction.executeWithoutResult(_ -> {
            refuseAnEvergreenKey(key);
            Optional<StepsOfATicket> box = tickets.ticket(key).map(ticket -> new StepsOfATicket(ticket, landings()));
            List<StepAfterLanding> open = box.map(StepsOfATicket::open).orElse(List.of());
            if (open.isEmpty()) {
                throw new Refusal(Rule.STEPS_AFTER_LANDING, key + " has no step after the merge waiting on the captain.");
            }
            Instant now = clock.now();
            open.forEach(step -> events.record(new StepAfterLandingClosed(step.task(), step.number(), verbatim), actor, now));
        });
    }

    private List<TaskId> slicesOfTheTicket(WorkKey key) {
        return transaction.execute(_ -> tickets.ticket(key).stream().flatMap(ticket -> ticket.slices().stream()).map(Task::id).toList());
    }

    private void requireTheInstalledBuildJudgedFor(List<TaskId> tasksToClose) {
        if (!updates.canJudgeWhatTheInstalledBuildHoldsOf(tasksToClose)) {
            throw new Refusal(Rule.STEPS_AFTER_LANDING, "The installed build cannot be read, so a look that waits for it might be closed unseen; tick again once it can be read.");
        }
    }

    private void refuseAnEvergreenKey(WorkKey key) {
        if (tickets.isEvergreen(key)) {
            throw new Refusal(Rule.STEPS_AFTER_LANDING, key + " is an evergreen key, so its deliveries form no ticket; tick them one by one with steps:<task>.");
        }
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
