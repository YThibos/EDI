package io.github.ythibos.edi.application.decision;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.adapter.store.TicketProposalStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.DecisionRaised;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.tracker.ProposedTicket;

@Service
public class RaiseDecision {

    private final TaskStore tasks;
    private final DecisionStore decisions;
    private final TicketProposalStore proposals;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RaiseDecision(TaskStore tasks, DecisionStore decisions, TicketProposalStore proposals, EventLog events, Clock clock,
            TransactionTemplate transaction) {
        this.tasks = tasks;
        this.decisions = decisions;
        this.proposals = proposals;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public DecisionNumber raise(TaskReference reference, DecisionCard card, Actor actor) {
        return transaction.execute(_ -> {
            Instant now = clock.now();
            Task task = tasks.get(reference);
            Optional<Decision> waiting = waitingDecision(reference, task, card);
            requireTheTicketCardOn(task, waiting, card);
            Decision decision = raisedOn(waiting, task, card, now);
            decisions.save(decision);
            tasks.update(heldUntilItIsAnswered(task, decision));
            events.record(new DecisionRaised(task.id(), decision.number(), card), actor, now);
            return decision.number();
        });
    }

    private Optional<Decision> waitingDecision(TaskReference reference, Task task, DecisionCard card) {
        return openDecisionNamedBy(reference).or(() -> openDecisionAskingTheSameAs(card, task));
    }

    private Optional<Decision> openDecisionNamedBy(TaskReference reference) {
        return reference instanceof TaskReference.ByDecision byNumber ? Optional.of(decisions.get(byNumber.number())).filter(Decision::isOpen) : Optional.empty();
    }

    private Optional<Decision> openDecisionAskingTheSameAs(DecisionCard card, Task task) {
        return decisions.everyOneOfTask(task.id()).stream()
                .filter(Decision::isOpen)
                .filter(open -> open.card().asksTheSameAs(card))
                .findFirst();
    }

    private void requireTheTicketCardOn(Task task, Optional<Decision> waiting, DecisionCard card) {
        proposals.of(task.id()).filter(proposed -> !proposed.isSettled()).map(ProposedTicket::proposal).ifPresent(proposal -> {
            waiting.ifPresent(open -> proposal.requireItsTitleKept(open.card(), card));
            proposal.requireItsOwnOptionsOn(card);
        });
    }

    private Decision raisedOn(Optional<Decision> waiting, Task task, DecisionCard card, Instant now) {
        return waiting.map(open -> open.reraised(card, now)).orElseGet(() -> Decision.raised(decisions.nextNumber(), task.id(), card, now));
    }

    private static Task heldUntilItIsAnswered(Task task, Decision decision) {
        return task.holds().openDecisions().contains(decision.number()) ? task : task.held(decision.holdOnItsTask());
    }
}
