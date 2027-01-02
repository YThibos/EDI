package io.github.ythibos.edi.domain.visor;

import java.util.Comparator;

public record DueExpression(Expression expression, Cause cause) implements Comparable<DueExpression> {

    private static final Comparator<DueExpression> ORDER = Comparator.comparing(DueExpression::expression).thenComparing(DueExpression::cause);

    public static DueExpression forAMessage(Expression expression) {
        return new DueExpression(expression, Cause.MESSAGE);
    }

    public static DueExpression forAnEvent(Expression expression) {
        return new DueExpression(expression, Cause.EVENT);
    }

    @Override
    public int compareTo(DueExpression other) {
        return ORDER.compare(this, other);
    }

    public enum Cause {
        MESSAGE,
        EVENT
    }
}
