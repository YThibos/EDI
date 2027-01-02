package io.github.ythibos.edi.domain.visor;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

import io.github.ythibos.edi.domain.visor.DueExpression.Cause;

public record DueExpressions(SortedMap<DueExpression, Duration> left, Optional<Expression> named, Instant at) {

    public DueExpressions {
        left = Collections.unmodifiableSortedMap(new TreeMap<>(left));
    }

    public static DueExpressions none(Instant at) {
        return new DueExpressions(Collections.emptySortedMap(), Optional.empty(), at);
    }

    public DueExpressions onceItIs(Instant now) {
        SortedMap<DueExpression, Duration> stillLeft = new TreeMap<>(left);
        Duration toPass = passedUntil(now);
        while (!stillLeft.isEmpty() && toPass.isPositive()) {
            toPass = toPass.minus(passedByTheShown(stillLeft, toPass));
        }
        return new DueExpressions(stillLeft, named, now);
    }

    public DueExpressions with(DueExpression due, Duration time) {
        SortedMap<DueExpression, Duration> withIt = new TreeMap<>(left);
        if (due.expression().isNamedOnce()) {
            withIt.putIfAbsent(due, time);
        } else {
            withIt.put(due, time);
        }
        return new DueExpressions(withIt, named, at);
    }

    public DueExpressions withoutTheAnswerToAnEarlierMessage() {
        SortedMap<DueExpression, Duration> others = new TreeMap<>(left);
        others.keySet().removeIf(due -> due.cause() == Cause.MESSAGE);
        return new DueExpressions(others, named, at);
    }

    public DueExpressions namingTheShown() {
        Optional<Expression> shown = shown();
        SortedMap<DueExpression, Duration> stillLeft = new TreeMap<>(left);
        named.filter(Expression::isNamedOnce)
                .filter(once -> !shown.equals(Optional.of(once)))
                .ifPresent(once -> stillLeft.keySet().removeIf(due -> due.expression() == once));
        return new DueExpressions(stillLeft, shown, at);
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

    private static Duration passedByTheShown(SortedMap<DueExpression, Duration> left, Duration toPass) {
        Expression shown = left.firstKey().expression();
        Duration leftOfIt = leftOf(shown, left);
        Duration passed = toPass.compareTo(leftOfIt) < 0 ? toPass : leftOfIt;
        left.replaceAll((due, time) -> due.expression() == shown ? time.minus(passed) : time);
        left.values().removeIf(time -> !time.isPositive());
        return passed;
    }

    private static Duration leftOf(Expression expression, SortedMap<DueExpression, Duration> left) {
        return left.entrySet().stream()
                .filter(due -> due.getKey().expression() == expression)
                .map(Map.Entry::getValue)
                .max(Comparator.naturalOrder())
                .orElse(Duration.ZERO);
    }
}
