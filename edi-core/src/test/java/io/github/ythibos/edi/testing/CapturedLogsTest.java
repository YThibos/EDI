package io.github.ythibos.edi.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.LoggerContext;

class CapturedLogsTest {

    private static final String LAMP_LOGGERS = "io.github.ythibos.edi.testing.lamps";
    private static final String HORN_LOGGERS = "io.github.ythibos.edi.testing.horns";

    @Test
    void keepsCapturingWhenAnotherTestConfiguresTheLoggingAnew() {
        try (CapturedLogs logs = CapturedLogs.ofEveryLogger()) {
            ((LoggerContext) LoggerFactory.getILoggerFactory()).reset();
            LoggerFactory.getLogger(CapturedLogsTest.class).info("Fitted the lamp after the reset");

            assertThat(logs.lines()).contains("Fitted the lamp after the reset");
        }
    }

    @Test
    void capturesOnlyTheNamedLoggersAndTheOnesBelowThem() {
        try (CapturedLogs logs = CapturedLogs.ofTheLoggersUnder(LAMP_LOGGERS)) {
            LoggerFactory.getLogger(LAMP_LOGGERS + ".harbour").info("Lit the harbour lamp");
            LoggerFactory.getLogger(HORN_LOGGERS).info("Sounded the horn");

            assertThat(logs.lines()).contains("Lit the harbour lamp").doesNotContain("Sounded the horn");
        }
    }

    @Test
    void readsItsLinesWhileOtherThreadsLog() {
        try (CapturedLogs logs = CapturedLogs.ofTheLoggersUnder(HORN_LOGGERS)) {
            CompletableFuture<Void> sounding = CompletableFuture.runAsync(() -> IntStream.range(0, 300)
                    .forEach(blast -> LoggerFactory.getLogger(HORN_LOGGERS + ".bridge").info("Sounded blast {}", blast)));

            while (!sounding.isDone()) {
                assertThat(logs.lines()).isNotNull();
            }

            assertThat(logs.lines()).filteredOn(line -> line.startsWith("Sounded blast ")).hasSize(300).contains("Sounded blast 299");
        }
    }
}
