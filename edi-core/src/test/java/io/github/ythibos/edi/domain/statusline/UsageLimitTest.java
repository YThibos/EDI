package io.github.ythibos.edi.domain.statusline;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class UsageLimitTest {

    private static final Instant RESET = Instant.parse("2026-10-15T09:10:00Z");

    @Test
    void endsAtItsResetAndNotBefore() {
        UsageLimit limit = new UsageLimit(85, Optional.of(RESET));

        assertThat(limit.hasEndedAt(RESET.minusSeconds(1))).isFalse();
        assertThat(limit.hasEndedAt(RESET)).isTrue();
        assertThat(limit.hasEndedAt(RESET.plusSeconds(1))).isTrue();
    }

    @Test
    void neverEndsWithoutANamedReset() {
        assertThat(new UsageLimit(85, Optional.empty()).hasEndedAt(RESET)).isFalse();
    }
}
