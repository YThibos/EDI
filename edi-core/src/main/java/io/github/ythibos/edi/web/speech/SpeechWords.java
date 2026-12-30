package io.github.ythibos.edi.web.speech;

import io.github.ythibos.edi.domain.speech.Hearing;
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

    public static String hearingOf(Hearing hearing) {
        return switch (hearing) {
            case HANDED_TO_SPEECH -> "handed to speech";
            case SPEECH_OFF -> "not read aloud, speech was off";
            case TURN_NOT_TYPED -> "not read aloud, the turn was not one the captain typed";
            case CAPTAIN_QUIET -> "not read aloud, the captain was quiet";
            case CAPTAIN_AWAY -> "not read aloud, the captain was away";
            case DEMO_HOLDS -> "not read aloud, a demo held";
            case REPLY_WITHOUT_WORDS -> "not read aloud, the reply had no words to read";
        };
    }
}
