package io.github.ythibos.edi.domain.speech;

import java.util.Arrays;
import java.util.stream.Collectors;

public enum SpeechSetting {
    VOICE("voice"),
    SPEED("speed"),
    MELODY("melody"),
    PITCH("pitch"),
    EFFECT("effect"),
    CHARACTER("character"),
    LONGEST_SPOKEN("longestSpoken");

    private final String word;

    SpeechSetting(String word) {
        this.word = word;
    }

    public static SpeechSetting named(String name) {
        return Arrays.stream(values()).filter(setting -> setting.word.equals(name.strip())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(name + " is not a speech setting; the settings are " + listed() + "."));
    }

    public static String listed() {
        return Arrays.stream(values()).map(SpeechSetting::word).collect(Collectors.joining(", "));
    }

    public String word() {
        return word;
    }
}
