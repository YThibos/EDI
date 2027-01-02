package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.FactReadings;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WalkThroughRewrite;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.ChecksLeftToThePrimary;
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
    private final JudgeStepsByTheirFacts facts;

    public ListStepsOnceMerged(EventLog events, DeliveryNotesQuery notes, StepsAfterLanding steps, JudgeStepsByTheirFacts facts) {
        this.events = events;
        this.notes = notes;
        this.steps = steps;
        this.facts = facts;
    }

    public FactReadings factsNamedBy(TaskId task) {
        return facts.readingsOf(notes.noteOf(task).stepsAfterLanding());
    }

    public void listStepsOf(TaskId task, MergeRequestAddress request, FactReadings readings, Actor actor, Instant at) {
        DeliveryNote note = notes.noteOf(task);
        Instant handOver = handOverOf(task, at);
        StepsAfterLandingListed listing = listingOf(note, task, request, handOver);
        List<DomainEvent> replacements = replacementsBy(listing, note, handOver);
        recordUnlessEmpty(listing, actor, at);
        replacements.forEach(replacement -> events.record(replacement, actor, at));
        facts.judgeTheStepsOf(task, readings, at);
        recordTheChecksLeftOf(task, actor, at);
    }

    private Instant handOverOf(TaskId task, Instant merged) {
        return events.stagesOf(task).stream().filter(reached -> reached.stage() == TaskStage.DELIVERED).map(StageReached::at)
                .reduce((_, later) -> later).orElse(merged);
    }

    private StepsAfterLandingListed listingOf(DeliveryNote note, TaskId task, MergeRequestAddress request, Instant handOver) {
        List<WrittenStep> written = withoutTheStopsTickedSince(handOver, stepsToList(note, request), task);
        return new StepsAfterLandingListed(task, written, note.goodToKnow(), note.provenBeforeLanding());
    }

    private static List<WrittenStep> stepsToList(DeliveryNote note, MergeRequestAddress request) {
        if (note.hasTheSectionAfterLanding() && !note.statesTheStepsAfterLanding()) {
            return List.of(WrittenStep.unmarked(unreadableNote(note, request)));
        }
        return note.stepsAfterLanding();
    }

    private static String unreadableNote(DeliveryNote note, MergeRequestAddress request) {
        return "The steps after the merge in the delivery note could not be read as a numbered list; read [the note's steps](#" + note.anchorOfTheSteps()
                + ") for [the request](" + request.url() + ").";
    }

    private List<WrittenStep> withoutTheStopsTickedSince(Instant handOver, List<WrittenStep> written, TaskId task) {
        List<StepAfterLanding> ticked = steps.stopsTickedBesideSince(task, handOver);
        return written.stream().filter(step -> ticked.stream().noneMatch(stop -> stop.written().asksTheSameAs(step))).toList();
    }

    private List<DomainEvent> replacementsBy(StepsAfterLandingListed listing, DeliveryNote note, Instant handOver) {
        WalkThroughRewrite rewrite = new WalkThroughRewrite(note, steps.openStopsBeside(listing.task()));
        List<StepAfterLanding> listed = StepsOfALanding.numbered(listing);
        return stopsTakenOver(rewrite, listed, listing.task(), handOver).stream()
                .flatMap(stop -> replaced(stop, rewrite, listed, listing.task()))
                .toList();
    }

    private List<StepAfterLanding> stopsTakenOver(WalkThroughRewrite rewrite, List<StepAfterLanding> listed, TaskId task, Instant handOver) {
        return Stream.concat(stopsDroppedSinceAndKept(handOver, listed, task), rewrite.replacedStops().stream()).toList();
    }

    private Stream<StepAfterLanding> stopsDroppedSinceAndKept(Instant handOver, List<StepAfterLanding> listed, TaskId task) {
        return steps.stopsReplacedBesideSince(task, handOver).stream().filter(stop -> listed.stream().map(StepAfterLanding::written).anyMatch(stop::isKeptBy));
    }

    private Stream<DomainEvent> replaced(StepAfterLanding stop, WalkThroughRewrite rewrite, List<StepAfterLanding> listed, TaskId by) {
        DomainEvent replaced = new StopReplaced(stop.task(), stop.number(), by, rewrite.reasonToLeaveOut(stop).orElse(null));
        return Stream.concat(Stream.of(replaced), whatWasFoundOf(stop, listed).stream());
    }

    private Optional<DomainEvent> whatWasFoundOf(StepAfterLanding stop, List<StepAfterLanding> listed) {
        return listed.stream().filter(step -> step.written().asksTheSameAs(stop.written())).findFirst()
                .flatMap(steps.standingOf(stop)::carriedOnto);
    }

    private void recordUnlessEmpty(StepsAfterLandingListed listing, Actor actor, Instant at) {
        if (!listing.steps().isEmpty() || !listing.goodToKnow().isEmpty() || !listing.proven().isEmpty()) {
            events.record(listing, actor, at);
        }
    }

    private void recordTheChecksLeftOf(TaskId task, Actor actor, Instant at) {
        List<StepAfterLanding> checks = steps.openForThePrimaryOf(task);
        if (!checks.isEmpty()) {
            events.record(new ChecksLeftToThePrimary(task, checks), actor, at);
        }
    }
}
