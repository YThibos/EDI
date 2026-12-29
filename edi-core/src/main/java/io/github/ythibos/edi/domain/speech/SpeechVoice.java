package io.github.ythibos.edi.domain.speech;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

public enum SpeechVoice {
    BF_ALICE,
    BF_EMMA,
    BF_ISABELLA,
    BF_LILY,
    BM_DANIEL,
    BM_FABLE,
    BM_GEORGE,
    BM_LEWIS;

    public static SpeechVoice named(String name) {
        return Arrays.stream(values()).filter(voice -> voice.word().equals(name.strip())).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Speech speaks in one of the British voices " + listed() + ", not \"" + name + "\"."));
    }

    public static String listed() {
        return Arrays.stream(values()).map(SpeechVoice::word).collect(Collectors.joining(", "));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }
}
