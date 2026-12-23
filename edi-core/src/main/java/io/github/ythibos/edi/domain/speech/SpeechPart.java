package io.github.ythibos.edi.domain.speech;

import java.util.List;

public enum SpeechPart {
    KOKORO("kokoro", "Kokoro model and voices"),
    ESPEAK_NG("espeak-ng", "espeak-ng library and data"),
    NVIDIA_LIBRARIES("cuda", "NVIDIA libraries for the graphics card");

    private final String directory;
    private final String description;

    SpeechPart(String directory, String description) {
        this.directory = directory;
        this.description = description;
    }

    public static List<SpeechPart> neededOn(SpeechDevice device) {
        return device == SpeechDevice.CUDA ? List.of(KOKORO, ESPEAK_NG, NVIDIA_LIBRARIES) : List.of(KOKORO, ESPEAK_NG);
    }

    public String directory() {
        return directory;
    }

    public String description() {
        return description;
    }
}
