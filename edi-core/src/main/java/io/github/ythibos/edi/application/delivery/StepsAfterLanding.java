package io.github.ythibos.edi.application.delivery;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class StepsAfterLanding {

    private final EventLog events;
    private final DeliveryNotesQuery notes;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public StepsAfterLanding(EventLog events, DeliveryNotesQuery notes, Clock clock, TransactionTemplate transaction) {
        this.events = events;
        this.notes = notes;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void listOnceMerged(TaskId task, MergeRequestAddress request, Actor actor, Instant at) {
        List<String> steps = stepsToList(task, request);
        if (!steps.isEmpty()) {
            events.record(new StepsAfterLandingListed(task, steps), actor, at);
        }
    }

    private List<String> stepsToList(TaskId task, MergeRequestAddress request) {
        DeliveryNote note = notes.noteOf(task);
        if (note.hasTheSectionAfterLanding() && !note.statesTheStepsAfterLanding()) {
            return List.of(unreadableNote(notes.noteFileOf(task), request));
        }
        return note.stepsAfterLanding();
    }

    private static String unreadableNote(Path note, MergeRequestAddress request) {
        return "The steps after the merge in the delivery note could not be read as a numbered list; read " + note + " for the request " + request.url() + ".";
    }

    public List<StepAfterLanding> open() {
        return transaction.execute(_ -> StepAfterLanding.openAmong(events.stepsListedAfterMerges(), events.stepsClosedAfterMerges()));
    }

    public List<StepAfterLanding> openOf(TaskId task) {
        return open().stream().filter(step -> step.task().equals(task)).toList();
    }

    public StepAfterLanding close(TaskId task, int number, String verbatim, Actor actor) {
        return transaction.execute(_ -> {
            StepAfterLanding step = openStep(task, number);
            events.record(new StepAfterLandingClosed(task, number, verbatim), actor, clock.now());
            return step;
        });
    }

    private StepAfterLanding openStep(TaskId task, int number) {
        return openOf(task).stream().filter(step -> step.number() == number).findFirst()
                .orElseThrow(() -> new Refusal(Rule.STEPS_AFTER_LANDING, noOpenStep(task, number)));
    }

    private String noOpenStep(TaskId task, int number) {
        List<StepAfterLanding> open = openOf(task);
        return open.isEmpty()
                ? task + " has no step after the merge waiting on the captain."
                : task + " has no open step " + number + "; its open steps are " + numbersOf(open) + ".";
    }

    private static String numbersOf(List<StepAfterLanding> open) {
        return String.join(", ", open.stream().map(step -> String.valueOf(step.number())).toList());
    }
}
