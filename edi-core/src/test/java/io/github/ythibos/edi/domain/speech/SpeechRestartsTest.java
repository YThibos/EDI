package io.github.ythibos.edi.domain.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class SpeechRestartsTest {

    private static final Instant SWITCHED_ON = Instant.parse("2026-12-28T09:00:00Z");

    @Test
    void allowsTheFirstStartAtOnce() {
        assertThat(SpeechRestarts.afresh().allowAStartAt(SWITCHED_ON)).isTrue();
    }

    @Test
    void allowsTheNextStartOnlyAMinuteAfterTheLast() {
        SpeechRestarts crashed = SpeechRestarts.afresh().startedAt(SWITCHED_ON).failed();

        assertThat(crashed.allowAStartAt(SWITCHED_ON.plus(Duration.ofSeconds(59)))).isFalse();
        assertThat(crashed.allowAStartAt(SWITCHED_ON.plus(Duration.ofMinutes(1)))).isTrue();
    }

    @Test
    void givesUpAfterThreeFailuresInARow() {
        SpeechRestarts restarts = SpeechRestarts.afresh();
        for (int failure = 0; failure < 3; failure++) {
            restarts = restarts.startedAt(SWITCHED_ON.plus(Duration.ofMinutes(failure))).failed();
        }

        assertThat(restarts.haveGivenUp()).isTrue();
        assertThat(restarts.allowAStartAt(SWITCHED_ON.plus(Duration.ofHours(1)))).isFalse();
    }

    @Test
    void countsFailuresAfreshOnceATextIsSpoken() {
        SpeechRestarts restarts = SpeechRestarts.afresh().startedAt(SWITCHED_ON).failed().startedAt(SWITCHED_ON.plus(Duration.ofMinutes(1))).failed()
                .spokeAText().failed();

        assertThat(restarts.failuresInARow()).isEqualTo(1);
        assertThat(restarts.haveGivenUp()).isFalse();
    }
}
