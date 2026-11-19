package io.github.ythibos.edi.application.decision;

import static java.util.function.Predicate.not;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.WakeStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionKeptOpen;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionMaybeOvertaken;
import io.github.ythibos.edi.domain.wake.WakeKind;

@Service
public class OvertakenDecisions {

    private final DecisionStore decisions;
    private final EventLog events;
    private final WakeStore wakes;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public OvertakenDecisions(DecisionStore decisions, EventLog events, WakeStore wakes, Clock clock, TransactionTemplate transaction) {
        this.decisions = decisions;
        this.events = events;
        this.wakes = wakes;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void settleTheFlagsOn(Decision answered) {
        wakes.settleEvery(WakeKind.MAYBE_OVERTAKEN, answered.task(), clock.now());
    }

    public void flagTheOpenOnesNamedBy(Decision answered) {
        Instant now = clock.now();
        answered.othersItsAnswerNames().stream()
                .flatMap(named -> decisions.numbered(named).stream())
                .filter(Decision::isOpen)
                .filter(open -> !decisions.isKeptOpenDespite(open.number(), answered.number()))
                .forEach(open -> events.record(new DecisionMaybeOvertaken(open.task(), open.number(), answered.number()), Actor.CORE, now));
    }

    public void flagEveryOneStillWaiting() {
        transaction.executeWithoutResult(_ -> {
            wakes.settleEvery(WakeKind.MAYBE_OVERTAKEN, clock.now());
            decisions.all().stream().filter(not(Decision::isOpen)).forEach(this::flagTheOpenOnesNamedBy);
        });
    }

    public Decision keepOpen(DecisionNumber open, DecisionNumber despite, Actor actor) {
        return transaction.execute(_ -> {
            Instant now = clock.now();
            Decision kept = decisions.get(open);
            kept.requireOpen();
            decisions.requireNumbered(despite);
            decisions.keepOpenDespite(open, despite, now);
            events.record(new DecisionKeptOpen(kept.task(), open, despite), actor, now);
            settleTheFlagsOn(kept);
            return kept;
        });
    }
}
