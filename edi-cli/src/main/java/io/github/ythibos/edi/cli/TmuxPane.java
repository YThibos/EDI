package io.github.ythibos.edi.cli;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.TimeUnit;

record TmuxPane(String socket, String pane) {

    private static final Duration PATIENCE = Duration.ofSeconds(2);
    private static final String WIDTH_FORMAT = "#{pane_width}";
    private static final String TTY_AND_SESSION_FORMAT = "#{pane_tty} #{session_name}";
    private static final int MOST_DIGITS = 5;
    private static final String ESCAPE = "\u001b";
    private static final String PASSTHROUGH_START = ESCAPE + "Ptmux;";
    private static final String OSC_SET_TITLE = "]0;";
    private static final String BELL = "\u0007";
    private static final String STRING_TERMINATOR = "\\";

    static Optional<TmuxPane> ofEnvironment(Map<String, String> environment) {
        String server = environment.get("TMUX");
        String pane = environment.get("TMUX_PANE");
        if (isBlank(server) || isBlank(pane)) {
            return Optional.empty();
        }
        return Optional.of(new TmuxPane(socketOf(server), pane));
    }

    OptionalInt width() {
        return answerTo("display-message", "-p", "-t", pane, WIDTH_FORMAT).map(TmuxPane::columnsIn).orElse(OptionalInt.empty());
    }

    boolean carrySessionNameAsTerminalTitle() {
        return answerTo("display-message", "-p", "-t", pane, TTY_AND_SESSION_FORMAT).flatMap(TmuxPane::ttyAndSessionIn).map(this::titledTerminalOf).orElse(false);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String socketOf(String server) {
        return server.split(",", 2)[0];
    }

    @SuppressWarnings("java:S4036") // tmux is found on the captain's own PATH, as the core finds git and gitleaks (docs/decisions/captain-report.md)
    private Optional<String> answerTo(String... command) {
        try {
            List<String> line = new ArrayList<>(List.of("tmux", "-S", socket));
            line.addAll(List.of(command));
            Process tmux = new ProcessBuilder(line).redirectError(Redirect.DISCARD).start();
            tmux.getOutputStream().close();
            return answeredBy(tmux);
        } catch (IOException unavailable) {
            return Optional.empty();
        }
    }

    private static Optional<String> answeredBy(Process tmux) throws IOException {
        try {
            if (!tmux.waitFor(PATIENCE.toMillis(), TimeUnit.MILLISECONDS) || tmux.exitValue() != 0) {
                tmux.destroyForcibly();
                return Optional.empty();
            }
            try (InputStream answer = tmux.getInputStream()) {
                return Optional.of(new String(answer.readAllBytes(), StandardCharsets.UTF_8).strip());
            }
        } catch (InterruptedException interrupted) {
            tmux.destroyForcibly();
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    private static OptionalInt columnsIn(String answer) {
        boolean isColumnCount = !answer.isEmpty() && answer.length() <= MOST_DIGITS && answer.chars().allMatch(Character::isDigit);
        return isColumnCount ? OptionalInt.of(Integer.parseInt(answer)) : OptionalInt.empty();
    }

    private static Optional<TtyAndSession> ttyAndSessionIn(String answer) {
        int separator = answer.indexOf(' ');
        String session = answer.substring(separator + 1);
        boolean usable = separator > 0 && !session.isEmpty() && session.chars().noneMatch(Character::isISOControl);
        return usable ? Optional.of(new TtyAndSession(answer.substring(0, separator), session)) : Optional.empty();
    }

    private boolean titledTerminalOf(TtyAndSession titled) {
        return answerTo("set-option", "-p", "-t", pane, "allow-passthrough", "on").isPresent()
                && written(titled.tty(), passedThroughToTheOuterTerminal(titled.session()));
    }

    private static boolean written(String tty, String text) {
        try (OutputStream terminal = Files.newOutputStream(Path.of(tty), StandardOpenOption.WRITE)) {
            terminal.write(text.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException unwritable) {
            return false;
        }
    }

    private static String passedThroughToTheOuterTerminal(String title) {
        return PASSTHROUGH_START + ESCAPE + ESCAPE + OSC_SET_TITLE + title + BELL + ESCAPE + STRING_TERMINATOR;
    }

    private record TtyAndSession(String tty, String session) {
    }
}
