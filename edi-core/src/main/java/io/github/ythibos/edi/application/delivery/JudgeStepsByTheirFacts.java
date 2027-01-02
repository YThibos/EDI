package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.delivery.FactReading;
import io.github.ythibos.edi.domain.delivery.FactReading.Met;
import io.github.ythibos.edi.domain.delivery.FactReading.NotYet;
import io.github.ythibos.edi.domain.delivery.FactReading.Unreadable;
import io.github.ythibos.edi.domain.delivery.FactReadings;
import io.github.ythibos.edi.domain.delivery.MetFact;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingMet;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactReadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactUnreadable;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class JudgeStepsByTheirFacts {

    private final StepsAfterLanding steps;
    private final StepFactReader reader;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public JudgeStepsByTheirFacts(StepsAfterLanding steps, StepFactReader reader, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.steps = steps;
        this.reader = reader;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void judgeEveryOpenStep() {
        FactReadings readings = readingsOf(openToTheirFact(steps.landings()));
        transaction.executeWithoutResult(_ -> judged(steps.landings(), readings, clock.now()));
    }

    FactReadings readingsOf(Collection<WrittenStep> written) {
        return reader.readingsOf(written);
    }

    void judgeTheStepsOf(TaskId task, FactReadings readings, Instant at) {
        judged(steps.landings().stream().filter(landing -> landing.task().equals(task)).toList(), readings, at);
    }

    private static List<WrittenStep> openToTheirFact(List<StepsOfALanding> landings) {
        return landings.stream().flatMap(landing -> landing.openToTheirFact().stream()).map(StepAfterLanding::written).toList();
    }

    private void judged(List<StepsOfALanding> landings, FactReadings readings, Instant at) {
        landings.forEach(landing -> landing.openToTheirFact().forEach(step -> readings.of(step.written())
                .flatMap(reading -> whatChanged(step, reading, landing.unreadableFactOf(step), at))
                .ifPresent(change -> events.record(change, Actor.CORE, at))));
    }

    private static Optional<DomainEvent> whatChanged(StepAfterLanding step, FactReading reading, Optional<String> unreadableBecause, Instant at) {
        return switch (reading) {
            case Met(String shownBy) -> Optional.of(new StepAfterLandingMet(step.task(), step.number(), new MetFact(step.written().fact(), shownBy, at)));
            case Unreadable(String because) when unreadableBecause.filter(because::equals).isEmpty() ->
                Optional.of(new StepFactUnreadable(step.task(), step.number(), because));
            case NotYet _ when unreadableBecause.isPresent() -> Optional.of(new StepFactReadable(step.task(), step.number()));
            case Unreadable _, NotYet _ -> Optional.empty();
        };
    }
}
