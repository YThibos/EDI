package io.github.ythibos.edi.application.decision;

import static java.util.function.Predicate.not;

import java.time.Instant;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TicketProposalStore;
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
    private final TicketProposalStore ticketProposals;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public OvertakenDecisions(DecisionStore decisions, EventLog events, WakeStore wakes, TicketProposalStore ticketProposals, Clock clock,
            TransactionTemplate transaction) {
        this.decisions = decisions;
        this.events = events;
        this.wakes = wakes;
        this.ticketProposals = ticketProposals;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void answered(Decision decided) {
        if (isFlagged(decided)) {
            raiseTheFlagsAgainOn(decided);
        }
        flagTheOpenOnesNamedBy(decided);
    }

    public void flagEveryOneStillWaiting() {
        transaction.executeWithoutResult(_ -> {
            wakes.settleEvery(WakeKind.MAYBE_OVERTAKEN, clock.now());
            answeredDecisions().forEach(this::flagTheOpenOnesNamedBy);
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
            raiseTheFlagsAgainOn(kept);
            return kept;
        });
    }

    private boolean isFlagged(Decision decided) {
        return answeredDecisions().anyMatch(answered -> answered.othersItsAnswerNames().contains(decided.number())
                && !decisions.isKeptOpenDespite(decided.number(), answered.number()));
    }

    private Stream<Decision> answeredDecisions() {
        return decisions.all().stream().filter(not(Decision::isOpen));
    }

    private void raiseTheFlagsAgainOn(Decision stopped) {
        wakes.settleEvery(WakeKind.MAYBE_OVERTAKEN, stopped.task(), clock.now());
        answeredDecisions().filter(answered -> !answered.number().equals(stopped.number()))
                .forEach(answered -> flagTheOpenOnesNamedBy(answered, open -> open.task().equals(stopped.task())));
    }

    private void flagTheOpenOnesNamedBy(Decision answered) {
        flagTheOpenOnesNamedBy(answered, _ -> true);
    }

    private void flagTheOpenOnesNamedBy(Decision answered, Predicate<Decision> among) {
        Instant now = clock.now();
        answered.othersItsAnswerNames().stream()
                .flatMap(named -> decisions.numbered(named).stream())
                .filter(Decision::isOpen)
                .filter(among)
                .filter(open -> !decisions.isKeptOpenDespite(open.number(), answered.number()))
                .forEach(open -> events.record(maybeOvertaken(open, answered), Actor.CORE, now));
    }

    private DecisionMaybeOvertaken maybeOvertaken(Decision open, Decision answered) {
        return new DecisionMaybeOvertaken(open.task(), open.number(), answered.number(), asksForItsTicket(open));
    }

    private boolean asksForItsTicket(Decision open) {
        return ticketProposals.of(open.task()).filter(proposed -> proposed.awaitsItsChoiceIn(open)).isPresent();
    }
}
