package io.github.ythibos.edi.application.call;

import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.CallTickStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.application.delivery.StepsAfterLanding;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.call.UnknownCall;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.CallTicked;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class TickACall {

    private final DecisionStore decisions;
    private final BoardStore boards;
    private final DeliveryStore deliveries;
    private final StepsAfterLanding stepsAfterLanding;
    private final CallTickStore ticks;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public TickACall(DecisionStore decisions, BoardStore boards, DeliveryStore deliveries, StepsAfterLanding stepsAfterLanding,
            CallTickStore ticks, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.decisions = decisions;
        this.boards = boards;
        this.deliveries = deliveries;
        this.stepsAfterLanding = stepsAfterLanding;
        this.ticks = ticks;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public CallKey tick(CallKey call, Actor actor, String verbatim) {
        return switch (call) {
            case CallKey.OfAStep step -> closedStep(step, verbatim, actor);
            case CallKey.OfTheSteps steps -> closedSteps(steps, verbatim, actor);
            case CallKey.OfATicket ticket -> closedTicket(ticket, verbatim, actor);
            case CallKey.OfADecision decision -> tickedOff(call, actor, () -> answered(decisions.get(decision.number()), call));
            case CallKey.OfABoard board -> tickedOff(call, actor, () -> roundAnswered(boards.get(board.board()).orElseThrow(() -> new UnknownCall(call)), call));
            case CallKey.OfAReview review -> tickedOff(call, actor, () -> settled(deliveries.of(review.task()).orElseThrow(() -> new UnknownCall(call)), call));
        };
    }

    private CallKey closedStep(CallKey.OfAStep step, String verbatim, Actor actor) {
        return transaction.execute(_ -> {
            stepsAfterLanding.close(step.task(), step.number(), verbatim, actor);
            tickTheMergedRequestsOf(stepsAfterLanding.landingsDealtWithOnceClosed(step.task()), actor);
            return step;
        });
    }

    private CallKey closedSteps(CallKey.OfTheSteps steps, String verbatim, Actor actor) {
        return transaction.execute(_ -> {
            stepsAfterLanding.closeEveryOpenStep(steps.task(), verbatim, actor);
            tickTheMergedRequestsOf(stepsAfterLanding.landingsDealtWithOnceClosed(steps.task()), actor);
            return steps;
        });
    }

    private CallKey closedTicket(CallKey.OfATicket ticket, String verbatim, Actor actor) {
        return transaction.execute(_ -> {
            tickTheMergedRequestsOf(stepsAfterLanding.closeEveryOpenStepOfTheTicket(ticket.key(), verbatim, actor), actor);
            return ticket;
        });
    }

    private void tickTheMergedRequestsOf(List<TaskId> landed, Actor actor) {
        deliveries.settledAwaitingTheirTick().stream().filter(delivery -> landed.contains(delivery.task()))
                .forEach(delivery -> tickedOff(new CallKey.OfAReview(delivery.task()), actor, () -> settled(delivery, new CallKey.OfAReview(delivery.task()))));
    }

    private CallKey tickedOff(CallKey call, Actor actor, Supplier<DealtWithCall> dealtWithCall) {
        return transaction.execute(_ -> {
            DealtWithCall dealtWith = dealtWithCall.get();
            Instant now = clock.now();
            ticks.tick(call, dealtWith.subject(), now);
            dealtWith.answeredOnTheBoard().forEach(decision -> ticks.tick(decision, null, now));
            events.record(new CallTicked(dealtWith.task(), call), actor, now);
            return call;
        });
    }

    private static DealtWithCall answered(Decision decision, CallKey call) {
        if (decision.isOpen()) {
            throw stillWaiting(call, "it is not answered yet");
        }
        return new DealtWithCall(decision.task(), null, List.of());
    }

    private DealtWithCall roundAnswered(Board board, CallKey call) {
        if (waitsOnTheCaptain(board)) {
            throw stillWaiting(call, "its round is not answered yet");
        }
        return new DealtWithCall(board.task(), null, decisionsAnsweredOnTheBoard(board));
    }

    private boolean waitsOnTheCaptain(Board board) {
        return board.waitsOnTheCaptain() || board.isListening() && board.bound().stream().map(decisions::get).anyMatch(Decision::isOpen);
    }

    private List<CallKey> decisionsAnsweredOnTheBoard(Board board) {
        return board.bound().stream().map(decisions::get).filter(TickACall::isAnsweredOnABoard)
                .<CallKey>map(decision -> new CallKey.OfADecision(decision.number())).toList();
    }

    private static boolean isAnsweredOnABoard(Decision decision) {
        return !decision.isOpen() && decision.answer().channel() == AnswerChannel.BOARD;
    }

    private static DealtWithCall settled(Delivery delivery, CallKey call) {
        if (delivery.isOpen()) {
            throw stillWaiting(call, "its request is still open");
        }
        return new DealtWithCall(delivery.task(), delivery.address().url(), List.of());
    }

    private static Refusal stillWaiting(CallKey call, String because) {
        return new Refusal(Rule.TICKED_WHEN_DEALT_WITH, call + " still waits on the captain, since " + because + "; it can be ticked once it is dealt with.");
    }

    private record DealtWithCall(TaskId task, String subject, List<CallKey> answeredOnTheBoard) {
    }
}
