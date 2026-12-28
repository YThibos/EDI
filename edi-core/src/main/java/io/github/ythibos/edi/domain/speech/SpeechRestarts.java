package io.github.ythibos.edi.domain.speech;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public record SpeechRestarts(int failuresInARow, Optional<Instant> lastStart) {

    public static final Duration AT_MOST_EVERY = Duration.ofMinutes(1);
    public static final int FAILURES_BEFORE_SPEECH_STAYS_OFF = 3;

    public static SpeechRestarts afresh() {
        return new SpeechRestarts(0, Optional.empty());
    }

    public boolean allowAStartAt(Instant now) {
        return !haveGivenUp() && lastStart.map(started -> !now.isBefore(started.plus(AT_MOST_EVERY))).orElse(true);
    }

    public boolean haveGivenUp() {
        return failuresInARow >= FAILURES_BEFORE_SPEECH_STAYS_OFF;
    }

    public SpeechRestarts startedAt(Instant now) {
        return new SpeechRestarts(failuresInARow, Optional.of(now));
    }

    public SpeechRestarts failed() {
        return new SpeechRestarts(failuresInARow + 1, lastStart);
    }

    public SpeechRestarts spokeAText() {
        return new SpeechRestarts(0, lastStart);
    }
}
