package io.github.ythibos.edi.domain.speech;

import java.time.Instant;
import java.util.Objects;

public record SpeechState(SpeechCondition condition, Instant since, String words) {

    public SpeechState {
        Objects.requireNonNull(condition, "Speech is always in some condition.");
        Objects.requireNonNull(since, "Speech entered its condition at some time.");
        words = Objects.requireNonNullElse(words, "");
    }

    public static SpeechState off(Instant since) {
        return new SpeechState(SpeechCondition.OFF, since, "");
    }

    public SpeechState becoming(SpeechCondition next, String nextWords, Instant now) {
        return condition == next && words.equals(nextWords) ? this : new SpeechState(next, now, nextWords);
    }
}
