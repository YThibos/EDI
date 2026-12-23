package io.github.ythibos.edi.testing;

import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Stream;

import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggerContextListener;
import ch.qos.logback.core.AppenderBase;

public final class CapturedLogs implements AutoCloseable {

    private final List<Logger> listened;
    private final boolean everyLoggerAtDebug;
    private final RecordedLines recorded = new RecordedLines();
    private final LoggerContextListener reattachedAfterAReset = new ReattachedAfterAReset();

    private CapturedLogs(List<Logger> listened, boolean everyLoggerAtDebug) {
        this.listened = listened;
        this.everyLoggerAtDebug = everyLoggerAtDebug;
        listen();
        if (everyLoggerAtDebug) {
            RootAtDebug.hold();
        }
        loggerContext().addListener(reattachedAfterAReset);
    }

    public static CapturedLogs ofEveryLogger() {
        return new CapturedLogs(List.of(rootLogger()), true);
    }

    public static CapturedLogs ofTheLoggersUnder(String... names) {
        return new CapturedLogs(Stream.of(names).map(name -> (Logger) LoggerFactory.getLogger(name)).toList(), false);
    }

    public List<String> lines() {
        return List.copyOf(recorded.lines);
    }

    @Override
    public void close() {
        loggerContext().removeListener(reattachedAfterAReset);
        listened.forEach(logger -> logger.detachAppender(recorded));
        recorded.stop();
        if (everyLoggerAtDebug) {
            RootAtDebug.release();
        }
    }

    private void listen() {
        recorded.start();
        listened.forEach(logger -> logger.addAppender(recorded));
    }

    private static Logger rootLogger() {
        return (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    }

    private static LoggerContext loggerContext() {
        return rootLogger().getLoggerContext();
    }

    private static final class RecordedLines extends AppenderBase<ILoggingEvent> {

        private final Queue<String> lines = new ConcurrentLinkedQueue<>();

        @Override
        protected void append(ILoggingEvent event) {
            Stream.of(event.getFormattedMessage(), event.getThrowableProxy() == null ? "" : event.getThrowableProxy().getMessage())
                    .map(line -> Objects.requireNonNullElse(line, ""))
                    .forEach(lines::add);
        }
    }

    private static final class RootAtDebug {

        private static final Object LOCK = new Object();
        private static int holders;
        private static Level levelFound;

        private static void hold() {
            synchronized (LOCK) {
                if (holders++ == 0) {
                    levelFound = rootLogger().getLevel();
                }
                rootLogger().setLevel(Level.DEBUG);
            }
        }

        private static void release() {
            synchronized (LOCK) {
                if (--holders == 0) {
                    rootLogger().setLevel(levelFound);
                }
            }
        }

        private static void lowerAgainAfterAReset() {
            synchronized (LOCK) {
                if (holders > 0) {
                    rootLogger().setLevel(Level.DEBUG);
                }
            }
        }
    }

    @SuppressWarnings("java:S1186") // only a reset detaches the capture; starting, stopping and level changes leave it in place
    private final class ReattachedAfterAReset implements LoggerContextListener {

        @Override
        public boolean isResetResistant() {
            return true;
        }

        @Override
        public void onReset(LoggerContext context) {
            listen();
            if (everyLoggerAtDebug) {
                RootAtDebug.lowerAgainAfterAReset();
            }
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
