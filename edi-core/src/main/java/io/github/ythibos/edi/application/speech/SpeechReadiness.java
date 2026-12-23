package io.github.ythibos.edi.application.speech;

import java.nio.file.Path;
import java.util.List;

import io.github.ythibos.edi.domain.speech.SpeechDevice;
import io.github.ythibos.edi.domain.speech.SpeechPartState;

public record SpeechReadiness(Path files, SpeechDevice device, List<SpeechPartState> parts, boolean pulseAudioClientInstalled) {

    public SpeechReadiness {
        parts = List.copyOf(parts);
    }

    public boolean isReady() {
        return everyPartIsReady() && pulseAudioClientInstalled;
    }

    public boolean everyPartIsReady() {
        return parts.stream().allMatch(SpeechPartState::isReady);
    }
}
