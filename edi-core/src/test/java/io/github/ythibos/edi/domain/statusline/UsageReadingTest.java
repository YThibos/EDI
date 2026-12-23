package io.github.ythibos.edi.domain.statusline;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

class UsageReadingTest {

    private static final Instant READ_AT = Instant.parse("2026-10-15T09:00:00Z");
    private static final Optional<UsageLimit> WEEKLY = Optional.of(new UsageLimit(72, Optional.empty()));

    @Test
    void isOutdatedOnceItIsOlderThanTenMinutes() {
        UsageReading reading = new UsageReading(Optional.empty(), WEEKLY, READ_AT);

        assertThat(reading.isOutdatedAt(READ_AT.plus(Duration.ofMinutes(10)))).isFalse();
        assertThat(reading.isOutdatedAt(READ_AT.plus(Duration.ofMinutes(10)).plusSeconds(1))).isTrue();
    }

    @Test
    void isTakenOnlyFromASessionThatNamesAUsageLimit() {
        assertThat(UsageReading.in(naming(WEEKLY), READ_AT)).contains(new UsageReading(Optional.empty(), WEEKLY, READ_AT));
        assertThat(UsageReading.in(naming(Optional.empty()), READ_AT)).isEmpty();
    }

    private static ClaudeSessionStatus naming(Optional<UsageLimit> weekly) {
        return new ClaudeSessionStatus(Optional.empty(), Optional.empty(), OptionalInt.empty(), new SessionTokens(0, 0, 0), Optional.empty(), weekly);
    }
}
