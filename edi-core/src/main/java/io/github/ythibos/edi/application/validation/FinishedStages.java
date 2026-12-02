package io.github.ythibos.edi.application.validation;

import java.time.Instant;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.FindingsRaised;
import io.github.ythibos.edi.domain.event.DomainEvent.StageFinished;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.ValidationPassed;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationStage;

@Component
public class FinishedStages {

    private final ValidationStore validations;
    private final EventLog events;
    private final Clock clock;

    public FinishedStages(ValidationStore validations, EventLog events, Clock clock) {
        this.validations = validations;
        this.events = events;
        this.clock = clock;
    }

    public Validation recorded(Validation withItsStageFinished, StageName stage) {
        Instant now = clock.now();
        Validation settled = withItsStageFinished.settledOnceEveryStageFinished();
        ValidationStage finished = settled.stage(stage).orElseThrow();
        validations.save(settled);
        events.record(new StageFinished(settled, finished), Actor.CORE, now);
        if (!finished.findings().isEmpty()) {
            events.record(new FindingsRaised(settled, finished), Actor.CORE, now);
        }
        if (!settled.isRunning()) {
            events.record(settled.passed() ? new ValidationPassed(settled) : new ValidationFailed(settled), Actor.CORE, now);
        }
        return settled;
    }
}
