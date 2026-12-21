package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.PlanStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class StepsAfterLanding {

    private final EventLog events;
    private final DeliveryNotesQuery notes;
    private final TaskStore tasks;
    private final PlanStore plans;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public StepsAfterLanding(EventLog events, DeliveryNotesQuery notes, TaskStore tasks, PlanStore plans, Clock clock, TransactionTemplate transaction) {
        this.events = events;
        this.notes = notes;
        this.tasks = tasks;
        this.plans = plans;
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

    public List<StepsOfALanding> landingsWithOpenSteps() {
        return transaction.execute(_ -> StepsOfALanding.amongEvents(events.stepEventsAfterMerges()).stream().filter(StepsOfALanding::waitsOnTheCaptain)
                .toList());
    }

    public List<StepAfterLanding> openOf(TaskId task) {
        return open().stream().filter(step -> step.task().equals(task)).toList();
    }

    public List<StepAfterLanding> openBeside(TaskId task) {
        return transaction.execute(_ -> {
            Set<TaskId> beside = tasksBeside(tasks.get(task));
            return open().stream().filter(step -> beside.contains(step.task())).toList();
        });
    }

    private Set<TaskId> tasksBeside(Task task) {
        Set<TaskId> beside = new HashSet<>(tasksOnTheWorkKeyOf(task));
        beside.addAll(tasksInThePlanOf(task));
        beside.remove(task.id());
        return beside;
    }

    private List<TaskId> tasksOnTheWorkKeyOf(Task task) {
        WorkKey key = task.intake().workKey();
        return key == null ? List.of() : tasks.keyedOn(key).stream().map(Task::id).toList();
    }

    private List<TaskId> tasksInThePlanOf(Task task) {
        return plans.headingOfTheSlice(task.id()).map(heading -> plans.get(heading.key()).tasks()).orElse(List.of());
    }

    public void close(TaskId task, int number, String verbatim, Actor actor) {
        transaction.executeWithoutResult(_ -> {
            List<StepAfterLanding> open = openOf(task);
            if (open.stream().noneMatch(candidate -> candidate.number() == number)) {
                throw new Refusal(Rule.STEPS_AFTER_LANDING, noOpenStep(task, number, open));
            }
            events.record(new StepAfterLandingClosed(task, number, verbatim), actor, clock.now());
        });
    }

    public void closeEveryOpenStep(TaskId task, String verbatim, Actor actor) {
        transaction.executeWithoutResult(_ -> {
            List<StepAfterLanding> open = openOf(task);
            if (open.isEmpty()) {
                throw new Refusal(Rule.STEPS_AFTER_LANDING, noOpenStep(task));
            }
            Instant now = clock.now();
            open.forEach(step -> events.record(new StepAfterLandingClosed(task, step.number(), verbatim), actor, now));
        });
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
