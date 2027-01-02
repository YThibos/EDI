package io.github.ythibos.edi.adapter.home;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.visor.Expression;
import io.github.ythibos.edi.domain.visor.Face;
import io.github.ythibos.edi.domain.visor.Visor;
import io.github.ythibos.edi.domain.visor.VisorSettings;

@Component
public class VisorPictures {

    private final Path home;
    private final MachineProfile machine;

    public VisorPictures(EdiHome home, MachineProfile machine) {
        this.home = home.root();
        this.machine = machine;
    }

    public boolean showAnExpression() {
        return Arrays.stream(Expression.values()).anyMatch(expression -> timeToShow(expression).isPresent());
    }

    public Optional<Duration> timeToShow(Expression expression) {
        VisorSettings settings = machine.visor();
        return pictureOf(expression, settings).map(_ -> expression.shownFor(settings.expressionShownFor()));
    }

    public boolean showSpeaking() {
        return pictureOf(Visor.SPEAKING, machine.visor()).isPresent();
    }

    private Optional<Path> pictureOf(Face face, VisorSettings settings) {
        return settings.pictureOf(face)
                .map(HomeRelativePath::expanded)
                .map(home::resolve)
                .filter(Files::isRegularFile);
    }
}
