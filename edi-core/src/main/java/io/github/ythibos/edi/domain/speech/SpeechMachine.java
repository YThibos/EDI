package io.github.ythibos.edi.domain.speech;

import java.time.Duration;
import java.util.Objects;

public record SpeechMachine(SpeechDevice device, int threads, int priority, Duration staleAfter, SpeechPlayer player) {

    public static final int USUAL_THREADS = 4;
    public static final Duration USUAL_STALE_AFTER = Duration.ofSeconds(10);

    private static final int HIGHEST_PRIORITY_WITHOUT_ROOT = 0;
    private static final int LOWEST_PRIORITY = 19;

    public SpeechMachine {
        Objects.requireNonNull(device, "Speech runs on a device.");
        Objects.requireNonNull(staleAfter, "Speech drops a text after a limit.");
        Objects.requireNonNull(player, "Speech plays through a player.");
        if (threads < 1) {
            throw new IllegalArgumentException("speech.threads holds " + threads + ", and speech needs at least one thread.");
        }
        if (priority < HIGHEST_PRIORITY_WITHOUT_ROOT || priority > LOWEST_PRIORITY) {
            throw new IllegalArgumentException("speech.priority holds " + priority + ", which is not a nice level from "
                    + HIGHEST_PRIORITY_WITHOUT_ROOT + " to " + LOWEST_PRIORITY + ".");
        }
        if (!staleAfter.isPositive()) {
            throw new IllegalArgumentException("speech.staleAfter holds " + staleAfter + ", and a text needs some time for its first audio.");
        }
    }

    public static SpeechMachine usualOn(SpeechDevice device) {
        return new SpeechMachine(device, USUAL_THREADS, device.usualPriority(), USUAL_STALE_AFTER, SpeechPlayer.UNNAMED);
    }
}
