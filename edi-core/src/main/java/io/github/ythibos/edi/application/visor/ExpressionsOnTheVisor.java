package io.github.ythibos.edi.application.visor;

import java.time.Duration;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.ExpressionPictures;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.visor.DueExpression;
import io.github.ythibos.edi.domain.visor.DueExpressions;
import io.github.ythibos.edi.domain.visor.Expression;
import io.github.ythibos.edi.domain.visor.Face;
import io.github.ythibos.edi.domain.visor.Visor;

@Component
public class ExpressionsOnTheVisor {

    private final ExpressionPictures pictures;
    private final Clock clock;
    private DueExpressions due;

    public ExpressionsOnTheVisor(ExpressionPictures pictures, Clock clock) {
        this.pictures = pictures;
        this.clock = clock;
        this.due = DueExpressions.none(clock.now());
    }

    synchronized void messageRead(Optional<Expression> answer) {
        due = due.onceItIs(clock.now()).withoutTheAnswerToAnEarlierMessage();
        becomesDue(DueExpression.forAMessage(Expression.READING));
        answer.map(DueExpression::forAMessage).ifPresent(this::becomesDue);
    }

    synchronized void eventRecorded(DomainEvent event) {
        due = due.onceItIs(clock.now());
        Expression.causedBy(event).map(DueExpression::forAnEvent).ifPresent(this::becomesDue);
    }

    synchronized void end() {
        due = DueExpressions.none(clock.now());
    }

    synchronized Face over(Visor visor) {
        if (!visor.givesWayToAnExpression()) {
            end();
            return visor;
        }
        due = due.onceItIs(clock.now()).withoutAnOvertakenGlance().namingTheShown();
        return due.shown().map(Face.class::cast).orElse(visor);
    }

    synchronized Optional<Duration> leftOfTheShown() {
        return due.leftOfTheShown();
    }

    private void becomesDue(DueExpression expression) {
        pictures.timeToShow(expression.expression()).ifPresent(time -> due = due.with(expression, time));
    }
}
