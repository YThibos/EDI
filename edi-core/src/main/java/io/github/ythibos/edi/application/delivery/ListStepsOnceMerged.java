package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WalkThroughRewrite;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.event.DomainEvent.StopReplaced;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;

@Service
public class ListStepsOnceMerged {

    private final EventLog events;
    private final DeliveryNotesQuery notes;
    private final StepsAfterLanding steps;

    public ListStepsOnceMerged(EventLog events, DeliveryNotesQuery notes, StepsAfterLanding steps) {
        this.events = events;
        this.notes = notes;
        this.steps = steps;
    }

    public void listStepsOf(TaskId task, MergeRequestAddress request, Actor actor, Instant at) {
        DeliveryNote note = notes.noteOf(task);
        WalkThroughRewrite rewrite = new WalkThroughRewrite(note, steps.openStopsBeside(task));
        StepsAfterLandingListed listing = new StepsAfterLandingListed(task, withoutTheStopsTickedSinceTheHandOver(stepsToList(note, task, request), task, at),
                note.goodToKnow(), note.provenBeforeLanding());
        if (holdsAnything(listing)) {
            events.record(listing, actor, at);
        }
        rewrite.replacedStops().stream().flatMap(stop -> replaced(stop, rewrite, StepsOfALanding.numbered(listing), task))
                .forEach(event -> events.record(event, actor, at));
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

    private List<WrittenStep> withoutTheStopsTickedSinceTheHandOver(List<WrittenStep> written, TaskId task, Instant merged) {
        List<StepAfterLanding> ticked = steps.stopsTickedBesideSince(task, handOverOf(task, merged));
        return written.stream().filter(step -> ticked.stream().noneMatch(stop -> stop.written().asksTheSameAs(step))).toList();
    }

    private Instant handOverOf(TaskId task, Instant merged) {
        return events.stagesOf(task).stream().filter(reached -> reached.stage() == TaskStage.DELIVERED).map(StageReached::at)
                .reduce((_, later) -> later).orElse(merged);
    }

    private static boolean holdsAnything(StepsAfterLandingListed listing) {
        return !listing.steps().isEmpty() || !listing.goodToKnow().isEmpty() || !listing.proven().isEmpty();
    }

    private Stream<DomainEvent> replaced(StepAfterLanding stop, WalkThroughRewrite rewrite, List<StepAfterLanding> listed, TaskId by) {
        DomainEvent replaced = new StopReplaced(stop.task(), stop.number(), by, rewrite.reasonToLeaveOut(stop).orElse(null));
        return Stream.concat(Stream.of(replaced), whatWasFoundOf(stop, listed).stream());
    }

    private Optional<DomainEvent> whatWasFoundOf(StepAfterLanding stop, List<StepAfterLanding> listed) {
        return listed.stream().filter(step -> step.written().asksTheSameAs(stop.written())).findFirst()
                .flatMap(steps.standingOf(stop)::carriedOnto);
    }
}
