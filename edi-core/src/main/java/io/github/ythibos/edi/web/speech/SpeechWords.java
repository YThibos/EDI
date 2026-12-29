package io.github.ythibos.edi.web.speech;

import io.github.ythibos.edi.domain.speech.SpeechState;

public final class SpeechWords {

    private static final String STARTING = "the speech program is starting";

    private SpeechWords() {
    }

    public static String stateOf(SpeechState state) {
        return switch (state.condition()) {
            case OFF -> "off";
            case STARTING, IDLE, DROPPED -> "idle";
            case SPEAKING -> "speaking";
            case ERROR -> "error";
        };
    }

    public static String wordsOf(SpeechState state) {
        return switch (state.condition()) {
            case STARTING -> STARTING;
            case OFF, IDLE, SPEAKING, DROPPED, ERROR -> state.words();
        };
    }
}
