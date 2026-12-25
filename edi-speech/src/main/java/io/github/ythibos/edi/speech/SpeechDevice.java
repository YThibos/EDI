package io.github.ythibos.edi.speech;

import java.util.Locale;

public enum SpeechDevice {
    CPU,
    CUDA;

    public static SpeechDevice named(String name) {
        return valueOf(name.toUpperCase(Locale.ROOT));
    }
}
