package io.github.ythibos.edi.domain.speech;

import java.util.List;

public record SpeechPartState(SpeechPart part, boolean installed, List<String> missingFiles, List<String> damagedFiles) {

    public SpeechPartState {
        missingFiles = List.copyOf(missingFiles);
        damagedFiles = List.copyOf(damagedFiles);
    }

    public static SpeechPartState notInstalled(SpeechPart part) {
        return new SpeechPartState(part, false, List.of(), List.of());
    }

    public static SpeechPartState checked(SpeechPart part, List<String> missingFiles, List<String> damagedFiles) {
        return new SpeechPartState(part, true, missingFiles, damagedFiles);
    }

    public boolean isReady() {
        return installed && missingFiles.isEmpty() && damagedFiles.isEmpty();
    }
}
