package io.github.ythibos.edi.domain.statusline;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public record UsageReading(Optional<UsageLimit> fiveHourLimit, Optional<UsageLimit> weeklyLimit, Instant readAt) {

    private static final Duration OUTDATED_AFTER = Duration.ofMinutes(10);

    public static Optional<UsageReading> in(ClaudeSessionStatus session, Instant readAt) {
        return session.namesAUsageLimit()
                ? Optional.of(new UsageReading(session.fiveHourLimit(), session.weeklyLimit(), readAt))
                : Optional.empty();
    }

    public boolean isOutdatedAt(Instant now) {
        return now.isAfter(readAt.plus(OUTDATED_AFTER));
    }
}
