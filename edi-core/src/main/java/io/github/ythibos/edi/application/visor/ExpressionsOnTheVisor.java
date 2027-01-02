package io.github.ythibos.edi.application.visor;

import java.time.Duration;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.ExpressionPictures;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.event.DomainEvent;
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
        becomesDue(Expression.READING);
        answer.ifPresent(this::becomesDue);
    }

    synchronized void eventRecorded(DomainEvent event) {
        due = due.onceItIs(clock.now());
        Expression.causedBy(event).ifPresent(this::becomesDue);
    }

    synchronized void end() {
        due = DueExpressions.none(clock.now());
    }

    synchronized Face over(Visor visor) {
        due = visor.givesWayToAnExpression() ? due.onceItIs(clock.now()) : DueExpressions.none(clock.now());
        return due.shown().map(Face.class::cast).orElse(visor);
    }

    synchronized Optional<Duration> leftOfTheShown() {
        return due.leftOfTheShown();
    }

    private void becomesDue(Expression expression) {
        pictures.timeToShow(expression).ifPresent(time -> due = due.with(expression, time));
    }
}
