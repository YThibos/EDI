package io.github.ythibos.edi.speech.playback;

import java.util.Locale;

public enum SpeechPlayer {
    PULSE,
    WINDOWS;

    public static SpeechPlayer named(String name) {
        return valueOf(name.toUpperCase(Locale.ROOT));
    }

    public Player player() {
        return switch (this) {
            case PULSE -> new PulseAudioPlayer();
            case WINDOWS -> new WindowsPlayer();
        };
    }
}
