package io.github.ythibos.edi.domain.task;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

public record WorkedTime(Duration active, Duration wallClock) {

    private static final Duration HALF_A_MINUTE = Duration.ofSeconds(30);

    public static Optional<WorkedTime> over(List<WorkMark> timeline, Instant until) {
        List<WorkMark> marks = marksInTimeOrderUntil(timeline, until);
        return firstDispatchIn(marks).map(start -> new WorkedTime(activeIn(marks, until), Duration.between(start, until)));
    }

    public static Optional<WorkedTime> within(List<WorkMark> timeline, Instant until, Instant from, Instant to) {
        List<WorkMark> marks = marksInTimeOrderUntil(timeline, until);
        return firstDispatchIn(marks).map(start -> new WorkedTime(activeIn(marks, until, from, to), overlapOf(start, until, from, to)));
    }

    public static Optional<Instant> firstWorkSince(List<WorkMark> timeline, Instant since, Instant until) {
        List<WorkMark> marks = marksInTimeOrderUntil(timeline, until);
        return IntStream.range(0, marks.size())
                .filter(index -> marks.get(index).isWorking() && nextMarkOrUntil(marks, index, until).isAfter(since))
                .mapToObj(index -> latestOf(marks.get(index).at(), since))
                .findFirst();
    }

    public boolean isNothing() {
        return active.isZero() && wallClock.isZero();
    }

    public long activeMinutes() {
        return nearestMinutesOf(active);
    }

    public long wallClockMinutes() {
        return nearestMinutesOf(wallClock);
    }

    private static List<WorkMark> marksInTimeOrderUntil(List<WorkMark> timeline, Instant until) {
        return timeline.stream().filter(mark -> !mark.at().isAfter(until)).sorted(Comparator.comparing(WorkMark::at)).toList();
    }

    private static Optional<Instant> firstDispatchIn(List<WorkMark> marks) {
        return marks.stream().filter(WorkMark::isDispatch).map(WorkMark::at).findFirst();
    }

    private static Duration activeIn(List<WorkMark> marks, Instant until) {
        return IntStream.range(0, marks.size())
                .filter(index -> marks.get(index).isWorking())
                .mapToObj(index -> Duration.between(marks.get(index).at(), nextMarkOrUntil(marks, index, until)))
                .reduce(Duration.ZERO, Duration::plus);
    }

    private static Duration activeIn(List<WorkMark> marks, Instant until, Instant from, Instant to) {
        return IntStream.range(0, marks.size())
                .filter(index -> marks.get(index).isWorking())
                .mapToObj(index -> overlapOf(marks.get(index).at(), nextMarkOrUntil(marks, index, until), from, to))
                .reduce(Duration.ZERO, Duration::plus);
    }

    private static Duration overlapOf(Instant start, Instant end, Instant from, Instant to) {
        Instant later = latestOf(start, from);
        Instant earlier = end.isBefore(to) ? end : to;
        return later.isBefore(earlier) ? Duration.between(later, earlier) : Duration.ZERO;
    }

    private static Instant latestOf(Instant one, Instant other) {
        return one.isAfter(other) ? one : other;
    }

    private static Instant nextMarkOrUntil(List<WorkMark> marks, int index, Instant until) {
        return index + 1 < marks.size() ? marks.get(index + 1).at() : until;
    }

    private static long nearestMinutesOf(Duration duration) {
        return duration.plus(HALF_A_MINUTE).toMinutes();
    }
}
