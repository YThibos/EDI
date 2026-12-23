package io.github.ythibos.edi.web.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.fleet.WaitsOn;

class BoardWordsTest {

    private static final Instant SINCE = Instant.parse("2026-12-20T09:00:00Z");

    @Test
    void namesWhomACardWaitsOn() {
        assertThat(BoardWords.who(WaitsOn.theCaptain(SINCE))).isEqualTo("you");
        assertThat(BoardWords.who(WaitsOn.aWorker(SINCE))).isEqualTo("a worker");
        assertThat(BoardWords.who(WaitsOn.someoneOutside("the harbour board", SINCE))).isEqualTo("the harbour board");
        assertThat(BoardWords.who(WaitsOn.nobody(SINCE))).isEqualTo("nobody");
    }

    @Test
    void tellsHowLongACardHasWaitedInHoursForTwoDaysThenInDays() {
        WaitsOn worker = WaitsOn.aWorker(SINCE);

        assertThat(BoardWords.waitsOn(worker, SINCE.plus(Duration.ofMinutes(59)))).isEqualTo("waits on a worker for under an hour");
        assertThat(BoardWords.waitsOn(worker, SINCE.plus(Duration.ofHours(1)))).isEqualTo("waits on a worker for 1 hour");
        assertThat(BoardWords.waitsOn(worker, SINCE.plus(Duration.ofHours(47)))).isEqualTo("waits on a worker for 47 hours");
        assertThat(BoardWords.waitsOn(worker, SINCE.plus(Duration.ofHours(72)))).isEqualTo("waits on a worker for 3 days");
    }

    @Test
    void marksStaleOnlyACardThatHasWaitedOnNobodyForLongerThanADay() {
        Instant aDayOn = SINCE.plus(Duration.ofDays(1));
        Instant pastADay = aDayOn.plusSeconds(1);

        assertThat(BoardWords.waitsOn(WaitsOn.nobody(SINCE), aDayOn)).isEqualTo("waits on nobody for 24 hours");
        assertThat(BoardWords.waitsOn(WaitsOn.nobody(SINCE), pastADay)).isEqualTo("waits on nobody for 24 hours, stale");
        assertThat(BoardWords.waitsOn(WaitsOn.theCaptain(SINCE), pastADay)).isEqualTo("waits on you for 24 hours");
        assertThat(BoardWords.waitsOn(WaitsOn.someoneOutside("the harbour board", SINCE), pastADay.plus(Duration.ofDays(5))))
                .isEqualTo("waits on the harbour board for 6 days");
    }
}
