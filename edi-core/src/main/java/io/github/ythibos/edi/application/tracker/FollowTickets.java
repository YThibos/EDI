package io.github.ythibos.edi.application.tracker;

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
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.Tracker;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftMerged;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftOpened;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftRecorded;
import io.github.ythibos.edi.domain.event.DomainEvent.StageChanged;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDispatched;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketAddedToSprint;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketLinked;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketTransitioned;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketUpdateRefused;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.tracker.SprintPlacement;
import io.github.ythibos.edi.domain.tracker.TicketWalk;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public class FollowTickets {

    public static final String FOLLOWER = "tickets";

    private static final Logger LOG = LoggerFactory.getLogger(FollowTickets.class);

    private final TaskStore tasks;
    private final ProjectRegistry registry;
    private final Trackers trackers;
    private final BookWorkedTime worklogs;
    private final RefusedTicketUpdates refusals;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public FollowTickets(TaskStore tasks, ProjectRegistry registry, Trackers trackers, BookWorkedTime worklogs, RefusedTicketUpdates refusals,
            EventLog events, Clock clock, TransactionTemplate transaction) {
        this.tasks = tasks;
        this.registry = registry;
        this.trackers = trackers;
        this.worklogs = worklogs;
        this.refusals = refusals;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void follow(LoggedEvent event) {
        List<TicketUpdate> updates = updatesAfter(event);
        if (!updates.isEmpty()) {
            followedTicketOf(event.task()).ifPresent(ticket -> updated(ticket, updates, event));
        }
        worklogs.bookAfter(event);
    }

    private static List<TicketUpdate> updatesAfter(LoggedEvent event) {
        if (event.isA(TaskDispatched.class) && WorkerId.parse(event.text("worker")).incarnation() == 1) {
            return List.of(TicketUpdate.SPRINT_PLACEMENT, TicketUpdate.WORK_STARTED);
        }
        if (event.isA(DraftRecorded.class) || event.isA(DraftOpened.class)) {
            return List.of(TicketUpdate.LINK);
        }
        if (isReadyForReview(event)) {
            return List.of(TicketUpdate.READY_FOR_REVIEW, TicketUpdate.SPRINT_PLACEMENT);
        }
        return event.isA(DraftMerged.class) ? List.of(TicketUpdate.MERGED) : List.of();
    }

    private static boolean isReadyForReview(LoggedEvent event) {
        return event.isA(StageChanged.class) && TaskStage.READY.word().equals(event.text("to"));
    }

    private Optional<FollowedTicket> followedTicketOf(TaskId id) {
        try {
            return transaction.execute(_ -> ticketOf(tasks.get(id)));
        } catch (Refusal unfollowable) {
            LOG.warn("Not following the ticket of {}: {}", id, unfollowable.getMessage());
            return Optional.empty();
        }
    }

    private Optional<FollowedTicket> ticketOf(Task task) {
        WorkKey key = task.intake().workKey();
        if (key == null || task.intake().projects().isEmpty()) {
            return Optional.empty();
        }
        ProjectEntry project = registry.entryOf(task.intake().projects().getFirst());
        boolean followed = project.tracker().isExternal() && !trackers.tracked(project).isEvergreen(key);
        return followed ? Optional.of(new FollowedTicket(task, key, project)) : Optional.empty();
    }

    private void updated(FollowedTicket ticket, List<TicketUpdate> updates, LoggedEvent event) {
        List<TicketUpdateRefused> refused = updates.stream().flatMap(update -> refusalOf(ticket, update, event).stream()).toList();
        refused.forEach(refusals::recorded);
    }

    private Optional<TicketUpdateRefused> refusalOf(FollowedTicket ticket, TicketUpdate update, LoggedEvent event) {
        try {
            applied(ticket, update, event);
            return Optional.empty();
        } catch (Refusal refused) {
            return Optional.of(new TicketUpdateRefused(ticket.task().id(), ticket.key(), update.sentence(), refused.getMessage()));
        }
    }

    private void applied(FollowedTicket ticket, TicketUpdate update, LoggedEvent event) {
        Tracker tracker = trackers.serving(ticket.project());
        switch (update) {
            case SPRINT_PLACEMENT -> placedInTheSprint(tracker, ticket);
            case LINK -> linked(tracker, ticket, event.text("url"));
            case WORK_STARTED -> walkedTo(trackers.workingStatus(), tracker, ticket);
            case READY_FOR_REVIEW -> walkedOnTo(trackers.readyForReviewStatus(), tracker, ticket);
            case MERGED -> walkedOnTo(trackers.mergedStatus(), tracker, ticket);
        }
    }

    private void placedInTheSprint(Tracker tracker, FollowedTicket ticket) {
        if (tracker.addToCurrentSprint(ticket.key()) instanceof SprintPlacement.Added added) {
            recorded(new TicketAddedToSprint(ticket.task().id(), ticket.key(), added.sprint()));
        }
    }

    private void linked(Tracker tracker, FollowedTicket ticket, String url) {
        tracker.link(ticket.key(), ticket.task().intake().title(), url);
        recorded(new TicketLinked(ticket.task().id(), ticket.key(), url));
    }

    private void walkedTo(String status, Tracker tracker, FollowedTicket ticket) {
        if (!trackers.workflow().isAt(statusOf(tracker, ticket), status)) {
            walked(status, tracker, ticket);
        }
    }

    private void walkedOnTo(String status, Tracker tracker, FollowedTicket ticket) {
        if (!trackers.workflow().hasReached(statusOf(tracker, ticket), status)) {
            walked(status, tracker, ticket);
        }
    }

    private static String statusOf(Tracker tracker, FollowedTicket ticket) {
        return tracker.verified(ticket.key()).status();
    }

    private void walked(String status, Tracker tracker, FollowedTicket ticket) {
        TicketWalk.Arrived arrived = tracker.walk(ticket.key(), status).arrivedAt(ticket.key(), status);
        if (arrived.moved()) {
            recorded(new TicketTransitioned(ticket.task().id(), ticket.key(), arrived.from(), arrived.to()));
        }
    }

    private void recorded(DomainEvent event) {
        transaction.executeWithoutResult(_ -> events.record(event, Actor.CORE, clock.now()));
    }

    private enum TicketUpdate {
        SPRINT_PLACEMENT("the sprint placement"),
        LINK("the link to its draft"),
        WORK_STARTED("the move into work"),
        READY_FOR_REVIEW("the move into review"),
        MERGED("the transition after its merge");

        private final String sentence;

        TicketUpdate(String sentence) {
            this.sentence = sentence;
        }

        String sentence() {
            return sentence;
        }
    }

    private record FollowedTicket(Task task, WorkKey key, ProjectEntry project) {
    }
}
