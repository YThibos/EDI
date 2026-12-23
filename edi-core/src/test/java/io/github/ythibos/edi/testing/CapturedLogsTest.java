package io.github.ythibos.edi.testing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.LoggerContext;

class CapturedLogsTest {

    @Test
    void keepsCapturingWhenAnotherTestConfiguresTheLoggingAnew() {
        try (CapturedLogs logs = CapturedLogs.ofEveryLogger()) {
            ((LoggerContext) LoggerFactory.getILoggerFactory()).reset();
            LoggerFactory.getLogger(CapturedLogsTest.class).info("Fitted the lamp after the reset");

            assertThat(logs.lines()).contains("Fitted the lamp after the reset");
        }
    }
}
