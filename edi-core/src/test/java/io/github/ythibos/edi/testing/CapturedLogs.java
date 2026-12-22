package io.github.ythibos.edi.testing;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggerContextListener;
import ch.qos.logback.core.read.ListAppender;

public final class CapturedLogs implements AutoCloseable {

    private final Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    private final Level levelFound = root.getLevel();
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final LoggerContextListener reattachedAfterAReset = new ReattachedAfterAReset();

    private CapturedLogs() {
        attach();
        root.getLoggerContext().addListener(reattachedAfterAReset);
    }

    private void attach() {
        appender.start();
        root.setLevel(Level.DEBUG);
        root.addAppender(appender);
    }

    public static CapturedLogs ofEveryLogger() {
        return new CapturedLogs();
    }

    public List<String> lines() {
        return List.copyOf(appender.list).stream()
                .flatMap(event -> Stream.of(event.getFormattedMessage(), event.getThrowableProxy() == null ? "" : event.getThrowableProxy().getMessage()))
                .map(line -> Objects.requireNonNullElse(line, ""))
                .toList();
    }

    @Override
    public void close() {
        root.getLoggerContext().removeListener(reattachedAfterAReset);
        root.detachAppender(appender);
        appender.stop();
        root.setLevel(levelFound);
    }

    @SuppressWarnings("java:S1186") // only a reset detaches the capture; starting, stopping and level changes leave it in place
    private final class ReattachedAfterAReset implements LoggerContextListener {

        @Override
        public boolean isResetResistant() {
            return true;
        }

        @Override
        public void onReset(LoggerContext context) {
            attach();
        }

        @Override
        public void onStart(LoggerContext context) {
        }

        @Override
        public void onStop(LoggerContext context) {
        }

        @Override
        public void onLevelChange(Logger logger, Level level) {
        }
    }
}
