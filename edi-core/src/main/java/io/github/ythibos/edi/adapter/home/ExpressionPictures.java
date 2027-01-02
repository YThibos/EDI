package io.github.ythibos.edi.adapter.home;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.visor.Expression;
import io.github.ythibos.edi.domain.visor.ExpressionSettings;

@Component
public class ExpressionPictures {

    private final Path home;
    private final MachineProfile machine;

    public ExpressionPictures(EdiHome home, MachineProfile machine) {
        this.home = home.root();
        this.machine = machine;
    }

    public boolean showAny() {
        return Arrays.stream(Expression.values()).anyMatch(expression -> timeToShow(expression).isPresent());
    }

    public Optional<Duration> timeToShow(Expression expression) {
        ExpressionSettings settings = machine.expressions();
        return settings.pictureOf(expression)
                .map(HomeRelativePath::expanded)
                .map(home::resolve)
                .filter(Files::isRegularFile)
                .map(_ -> expression.shownFor(settings.shownFor()));
    }
}
