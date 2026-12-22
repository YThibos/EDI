package io.github.ythibos.edi.domain.task;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public record UnbookedWork(Duration spent, Instant from) {

    public static Optional<UnbookedWork> over(List<WorkMark> timeline, List<BookedWork> booked, Instant until) {
        Duration spent = wholeMinutesWorked(timeline, until).minus(bookedIn(booked));
        if (!spent.isPositive()) {
            return Optional.empty();
        }
        Instant since = lastMeasuredIn(booked);
        return Optional.of(new UnbookedWork(spent, WorkedTime.firstWorkSince(timeline, since, until).orElse(until)));
    }

    public long minutes() {
        return spent.toMinutes();
    }

    private static Duration wholeMinutesWorked(List<WorkMark> timeline, Instant until) {
        return WorkedTime.over(timeline, until).map(worked -> Duration.ofMinutes(worked.active().toMinutes())).orElse(Duration.ZERO);
    }

    private static Duration bookedIn(List<BookedWork> booked) {
        return booked.stream().map(BookedWork::spent).reduce(Duration.ZERO, Duration::plus);
    }

    private static Instant lastMeasuredIn(List<BookedWork> booked) {
        return booked.stream().map(BookedWork::workedUntil).max(Comparator.naturalOrder()).orElse(Instant.MIN);
    }
}
