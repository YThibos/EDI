package io.github.ythibos.edi.domain.visor;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Predicate;

import io.github.ythibos.edi.domain.visor.DueExpression.Cause;

public record DueExpressions(SortedMap<DueExpression, Duration> left, Optional<Expression> named, Instant at) {

    public DueExpressions {
        left = Collections.unmodifiableSortedMap(new TreeMap<>(left));
    }

    public static DueExpressions none(Instant at) {
        return new DueExpressions(Collections.emptySortedMap(), Optional.empty(), at);
    }

    public DueExpressions onceItIs(Instant now) {
        return new DueExpressions(leftAfter(passedUntil(now), left), named, now);
    }

    public DueExpressions with(DueExpression due, Duration time) {
        SortedMap<DueExpression, Duration> withIt = new TreeMap<>(left);
        if (due.expression() == Expression.GLANCE) {
            withIt.putIfAbsent(due, time);
        } else {
            withIt.put(due, time);
        }
        return new DueExpressions(withIt, named, at);
    }

    public DueExpressions withoutTheAnswerToAnEarlierMessage() {
        return without(due -> due.cause() == Cause.MESSAGE);
    }

    public DueExpressions withoutAnOvertakenGlance() {
        return isTheNamedGlanceOvertaken() ? without(due -> due.expression() == Expression.GLANCE) : this;
    }

    public DueExpressions namingTheShown() {
        return new DueExpressions(left, shown(), at);
    }

    public Optional<Expression> shown() {
        return Optional.ofNullable(left.firstEntry()).map(first -> first.getKey().expression());
    }

    public Optional<Duration> leftOfTheShown() {
        return shown().map(expression -> leftOf(expression, left));
    }

    private Duration passedUntil(Instant now) {
        return now.isBefore(at) ? Duration.ZERO : Duration.between(at, now);
    }

    private static SortedMap<DueExpression, Duration> leftAfter(Duration toPass, SortedMap<DueExpression, Duration> left) {
        if (left.isEmpty() || !toPass.isPositive()) {
            return left;
        }
        Expression shown = left.firstKey().expression();
        Duration passed = Collections.min(List.of(toPass, leftOf(shown, left)));
        return leftAfter(toPass.minus(passed), leftOnceShownFor(passed, shown, left));
    }

    private static Duration leftOf(Expression expression, SortedMap<DueExpression, Duration> left) {
        return left.entrySet().stream()
                .filter(due -> due.getKey().expression() == expression)
                .map(Map.Entry::getValue)
                .max(Comparator.naturalOrder())
                .orElse(Duration.ZERO);
    }

    private static SortedMap<DueExpression, Duration> leftOnceShownFor(Duration passed, Expression shown, SortedMap<DueExpression, Duration> left) {
        SortedMap<DueExpression, Duration> stillLeft = new TreeMap<>(left);
        stillLeft.replaceAll((due, time) -> due.expression() == shown ? time.minus(passed) : time);
        stillLeft.values().removeIf(time -> !time.isPositive());
        return stillLeft;
    }

    private DueExpressions without(Predicate<DueExpression> dropped) {
        SortedMap<DueExpression, Duration> others = new TreeMap<>(left);
        others.keySet().removeIf(dropped);
        return new DueExpressions(others, named, at);
    }

    private boolean isTheNamedGlanceOvertaken() {
        return named.equals(Optional.of(Expression.GLANCE)) && !shown().equals(named);
    }
}
