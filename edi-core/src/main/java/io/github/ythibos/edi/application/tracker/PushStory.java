package io.github.ythibos.edi.application.tracker;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.LoggedEvent;
import io.github.ythibos.edi.adapter.store.RuleFirings;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.tracker.TrackerUnavailable;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.CloneRefresh;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StoryNotPushed;
import io.github.ythibos.edi.domain.event.DomainEvent.StoryPushed;
import io.github.ythibos.edi.domain.event.DomainEvent.TicketUpdateRefused;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.rule.RuleFired;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.tracker.StoryLookup;
import io.github.ythibos.edi.domain.tracker.StoryPush;
import io.github.ythibos.edi.domain.tracker.StoryPush.Failed;
import io.github.ythibos.edi.domain.tracker.StoryPush.Pushed;
import io.github.ythibos.edi.domain.tracker.StoryPush.Skipped;
import io.github.ythibos.edi.domain.tracker.TrackerKind;

@Component
public class PushStory {

    private static final Logger LOG = LoggerFactory.getLogger(PushStory.class);
    private static final String THE_DESCRIPTION = "the story's description";

    private final TaskStore tasks;
    private final ProjectRegistry registry;
    private final Trackers trackers;
    private final Git git;
    private final EventLog events;
    private final RuleFirings firings;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public PushStory(TaskStore tasks, ProjectRegistry registry, Trackers trackers, Git git, EventLog events, RuleFirings firings, Clock clock,
            TransactionTemplate transaction) {
        this.tasks = tasks;
        this.registry = registry;
        this.trackers = trackers;
        this.git = git;
        this.events = events;
        this.firings = firings;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void afterTheMergeOf(CloneRefresh refresh) {
        storyToPush(refresh.task()).ifPresent(story -> recorded(story, pushed(story, refresh)));
    }

    public Optional<StoryPush> outcomeOf(TaskId task) {
        return transaction.execute(_ -> events.ofTask(task).stream().flatMap(event -> outcomeOf(event).stream()).findFirst());
    }

    private Optional<StoryToPush> storyToPush(TaskId id) {
        try {
            return transaction.execute(_ -> storyOf(id));
        } catch (Refusal unpushable) {
            LOG.warn("Not pushing the story of {}: {}", id, unpushable.getMessage());
            return Optional.empty();
        }
    }

    private Optional<StoryToPush> storyOf(TaskId id) {
        Task task = tasks.get(id);
        if (task.intake().workKey() == null || task.intake().projects().isEmpty() || outcomeOf(id).isPresent()) {
            return Optional.empty();
        }
        ProjectEntry project = registry.entryOf(task.intake().projects().getFirst());
        WorkKey key = task.intake().workKey();
        return isOnJira(project) && !trackers.tracked(project).isEvergreen(key)
                ? project.stories().map(directory -> new StoryToPush(id, key, project, directory))
                : Optional.empty();
    }

    private static boolean isOnJira(ProjectEntry project) {
        return project.tracker() == TrackerKind.JIRA;
    }

    private StoryPush pushed(StoryToPush story, CloneRefresh refresh) {
        try {
            return switch (lookedUp(story, refresh)) {
                case StoryLookup.Found found -> described(story, found);
                case StoryLookup.Unusable unusable -> new Skipped(story.key(), unusable.because());
            };
        } catch (Refusal | TrackerUnavailable | ProgramFailure failed) {
            return new Failed(story.key(), failed.getMessage());
        }
    }

    private StoryLookup lookedUp(StoryToPush story, CloneRefresh refresh) {
        Path clone = story.project().projectClone();
        String base = refresh.baseRef();
        return StoryLookup.of(story.key(), git.pathsUnder(clone, base, story.directory()), path -> git.contentAt(clone, base, path));
    }

    private StoryPush described(StoryToPush story, StoryLookup.Found found) {
        trackers.serving(story.project()).describe(story.key(), found.text());
        return new Pushed(story.key(), found.path());
    }

    private void recorded(StoryToPush story, StoryPush push) {
        transaction.executeWithoutResult(_ -> {
            Instant now = clock.now();
            switch (push) {
                case Pushed pushed -> events.record(new StoryPushed(story.task(), pushed.key(), pushed.file()), Actor.CORE, now);
                case Skipped skipped -> events.record(new StoryNotPushed(story.task(), skipped.key(), skipped.because()), Actor.CORE, now);
                case Failed failed -> recordedAsRefused(new TicketUpdateRefused(story.task(), failed.key(), THE_DESCRIPTION, failed.because()), now);
            }
        });
    }

    private void recordedAsRefused(TicketUpdateRefused refused, Instant now) {
        events.record(refused, Actor.CORE, now);
        firings.record(RuleFired.warned(Rule.TICKET_UPDATE, Actor.CORE, refused.task(), refused.because()), now);
    }

    private static Optional<StoryPush> outcomeOf(LoggedEvent event) {
        if (event.isA(StoryPushed.class)) {
            return Optional.of(new Pushed(WorkKey.parse(event.text("key")), event.text("file")));
        }
        if (event.isA(StoryNotPushed.class)) {
            return Optional.of(new Skipped(WorkKey.parse(event.text("key")), event.text("because")));
        }
        return event.isA(TicketUpdateRefused.class) && THE_DESCRIPTION.equals(event.text("update"))
                ? Optional.of(new Failed(WorkKey.parse(event.text("key")), event.text("because")))
                : Optional.empty();
    }

    private record StoryToPush(TaskId task, WorkKey key, ProjectEntry project, String directory) {
    }
}
