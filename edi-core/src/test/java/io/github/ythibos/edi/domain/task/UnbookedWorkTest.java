package io.github.ythibos.edi.domain.task;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.status.StatusState;

class UnbookedWorkTest {

    private static final Instant DISPATCHED = Instant.parse("2026-11-02T08:00:00Z");
    private static final Instant WORKING = DISPATCHED.plus(Duration.ofMinutes(4));
    private static final Instant DONE = WORKING.plus(Duration.ofMinutes(40)).plusSeconds(50);
    private static final Instant FIX_ROUND = DONE.plus(Duration.ofHours(3));
    private static final Instant FIX_DONE = FIX_ROUND.plus(Duration.ofMinutes(9)).plusSeconds(20);
    private static final List<WorkMark> TIMELINE = List.of(WorkMark.dispatched(DISPATCHED), WorkMark.reported(WORKING, StatusState.WORKING),
            WorkMark.reported(DONE, StatusState.DONE), WorkMark.working(FIX_ROUND), WorkMark.reported(FIX_DONE, StatusState.DONE));

    @Test
    void booksTheWholeMinutesWorkedFromTheFirstStretch() {
        assertThat(UnbookedWork.over(TIMELINE, List.of(), DONE)).contains(new UnbookedWork(Duration.ofMinutes(40), WORKING));
    }

    @Test
    void booksOnlyWhatTheEarlierBookingsLeftFromTheFirstStretchAfterThem() {
        List<BookedWork> booked = List.of(new BookedWork(Duration.ofMinutes(40), DONE));

        assertThat(UnbookedWork.over(TIMELINE, booked, FIX_DONE)).contains(new UnbookedWork(Duration.ofMinutes(10), FIX_ROUND));
    }

    @Test
    void booksNothingOnceEveryWholeMinuteIsBooked() {
        List<BookedWork> booked = List.of(new BookedWork(Duration.ofMinutes(40), DONE), new BookedWork(Duration.ofMinutes(10), FIX_DONE));

        assertThat(UnbookedWork.over(TIMELINE, booked, FIX_DONE.plus(Duration.ofDays(1)))).isEmpty();
        assertThat(UnbookedWork.over(List.of(), List.of(), DONE)).isEmpty();
    }
}
