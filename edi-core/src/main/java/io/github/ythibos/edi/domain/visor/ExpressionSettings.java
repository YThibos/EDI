package io.github.ythibos.edi.domain.visor;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

public record ExpressionSettings(boolean on, Duration shownFor, Map<Expression, String> pictures) {

    public static final Duration SHOWN_FOR = Duration.ofSeconds(10);

    public ExpressionSettings {
        if (!shownFor.isPositive()) {
            throw new IllegalArgumentException("visor.shownFor is " + shownFor + ", while an expression is shown for longer than no time.");
        }
        pictures = Map.copyOf(pictures);
    }

    public Optional<String> pictureOf(Expression expression) {
        return on ? Optional.ofNullable(pictures.get(expression)) : Optional.empty();
    }
}
