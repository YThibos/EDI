package io.github.ythibos.edi.domain.visor;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

public record DueExpressions(SortedMap<Expression, Duration> left, Instant at) {

    public DueExpressions {
        left = Collections.unmodifiableSortedMap(new TreeMap<>(left));
    }

    public static DueExpressions none(Instant at) {
        return new DueExpressions(Collections.emptySortedMap(), at);
    }

    public DueExpressions onceItIs(Instant now) {
        SortedMap<Expression, Duration> stillLeft = new TreeMap<>(left);
        Duration passed = passedUntil(now);
        while (!stillLeft.isEmpty() && passed.compareTo(stillLeft.firstEntry().getValue()) >= 0) {
            passed = passed.minus(stillLeft.pollFirstEntry().getValue());
        }
        if (!stillLeft.isEmpty()) {
            stillLeft.merge(stillLeft.firstKey(), passed, Duration::minus);
        }
        return new DueExpressions(stillLeft, now);
    }

    public DueExpressions with(Expression expression, Duration time) {
        SortedMap<Expression, Duration> withIt = new TreeMap<>(left);
        if (expression.isNamedOnce()) {
            withIt.putIfAbsent(expression, time);
        } else {
            withIt.put(expression, time);
        }
        return new DueExpressions(withIt, at);
    }

    public DueExpressions withoutTheAnswerToAnEarlierMessage() {
        SortedMap<Expression, Duration> others = new TreeMap<>(left);
        others.keySet().removeIf(Expression::onlyAnswersAMessage);
        return new DueExpressions(others, at);
    }

    public Optional<Expression> shown() {
        return Optional.ofNullable(left.firstEntry()).map(Map.Entry::getKey);
    }

    public Optional<Duration> leftOfTheShown() {
        return Optional.ofNullable(left.firstEntry()).map(Map.Entry::getValue);
    }

    private Duration passedUntil(Instant now) {
        return now.isBefore(at) ? Duration.ZERO : Duration.between(at, now);
    }
}
