package io.github.ythibos.edi.application.tracker;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.LoggedEvent;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.WorkBookingCutOver;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.WorkedTimes;
import io.github.ythibos.edi.application.tracker.Trackers.WorklogTicket;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StageChanged;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskCleanedUp;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDispatched;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketUpdateRefused;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkBooked;
import io.github.ythibos.edi.domain.task.BookedWork;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.UnbookedWork;
import io.github.ythibos.edi.domain.tracker.Worklog;

@Component
public class BookWorkedTime {

    private static final Logger LOG = LoggerFactory.getLogger(BookWorkedTime.class);
    private static final String THE_WORKLOG = "the worklog";

    private final TaskStore tasks;
    private final ProjectRegistry registry;
    private final Trackers trackers;
    private final WorkedTimes workedTimes;
    private final EventLog events;
    private final WorkBookingCutOver cutOver;
    private final RefusedTicketUpdates refusals;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public BookWorkedTime(TaskStore tasks, ProjectRegistry registry, Trackers trackers, WorkedTimes workedTimes,
            EventLog events, WorkBookingCutOver cutOver, RefusedTicketUpdates refusals, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.registry = registry;
        this.trackers = trackers;
        this.workedTimes = workedTimes;
        this.events = events;
        this.cutOver = cutOver;
        this.refusals = refusals;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void bookAfter(LoggedEvent event) {
        if (isABookingMoment(event)) {
            bookableTaskOf(event.task()).ifPresent(task -> booked(task, event.at()));
        }
    }

    private static boolean isABookingMoment(LoggedEvent event) {
        return isTheAcceptedDone(event) || event.isA(TaskCleanedUp.class);
    }

    private static boolean isTheAcceptedDone(LoggedEvent event) {
        return event.isA(StageChanged.class) && TaskStage.DELIVERED.word().equals(event.text("to")) && wasOngoing(event);
    }

    private static boolean wasOngoing(LoggedEvent stageChanged) {
        return TaskStage.named(stageChanged.text("from")).isOngoing();
    }

    private Optional<BookableTask> bookableTaskOf(TaskId id) {
        try {
            return transaction.execute(_ -> Optional.of(tasks.get(id))
                    .filter(BookWorkedTime::isKeyedOnAProject)
                    .filter(this::wasFirstDispatchedOnceTheCoreBooked)
                    .map(this::withItsProject));
        } catch (Refusal unbookable) {
            LOG.warn("Not booking the time of {}: {}", id, unbookable.getMessage());
            return Optional.empty();
        }
    }

    private static boolean isKeyedOnAProject(Task task) {
        return task.intake().workKey() != null && !task.intake().projects().isEmpty();
    }

    private boolean wasFirstDispatchedOnceTheCoreBooked(Task task) {
        return events.ofTask(task.id()).stream().filter(event -> event.isA(TaskDispatched.class)).findFirst().filter(cutOver::precedes).isPresent();
    }

    private BookableTask withItsProject(Task task) {
        return new BookableTask(task, registry.entryOf(task.intake().projects().getFirst()));
    }

    private void booked(BookableTask bookable, Instant workedUntil) {
        Task task = bookable.task();
        try {
            trackers.worklogTicketOf(bookable.project(), task.intake().workKey()).ifPresent(ticket -> bookedOn(ticket, task, workedUntil));
        } catch (Refusal refused) {
            refusals.recorded(new TicketUpdateRefused(task.id(), task.intake().workKey(), THE_WORKLOG, refused.getMessage()));
        }
    }

    private void bookedOn(WorklogTicket ticket, Task task, Instant workedUntil) {
        unbookedWorkOf(task.id(), workedUntil).ifPresent(unbooked -> logged(ticket, task, unbooked, workedUntil));
    }

    private Optional<UnbookedWork> unbookedWorkOf(TaskId task, Instant workedUntil) {
        return transaction.execute(_ -> UnbookedWork.over(workedTimes.workMarksOf(task), bookedWorkOf(task), workedUntil));
    }

    private List<BookedWork> bookedWorkOf(TaskId task) {
        return events.ofTask(task).stream().filter(event -> event.isA(WorkBooked.class)).map(BookWorkedTime::bookedWorkIn).toList();
    }

    private static BookedWork bookedWorkIn(LoggedEvent booked) {
        return new BookedWork(Duration.ofMinutes(Long.parseLong(booked.text("minutes"))), Instant.parse(booked.text("workedUntil")));
    }

    private void logged(WorklogTicket ticket, Task task, UnbookedWork unbooked, Instant workedUntil) {
        ticket.tracker().book(ticket.key(), new Worklog(unbooked.spent(), unbooked.from().atZone(clock.zone()), task.intake().title()));
        WorkBooked booked = new WorkBooked(task.id(), ticket.key(), unbooked.minutes(), unbooked.from(), workedUntil);
        transaction.executeWithoutResult(_ -> events.record(booked, Actor.CORE, clock.now()));
    }

    private record BookableTask(Task task, ProjectEntry project) {
    }
}
