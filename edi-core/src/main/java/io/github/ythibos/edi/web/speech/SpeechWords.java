package io.github.ythibos.edi.web.speech;

import java.util.List;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.primary.TurnKind;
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
            case KIND_NOT_CHOSEN -> "not read aloud, that kind was switched off";
            case CAPTAIN_QUIET -> "not read aloud, the captain was quiet";
            case CAPTAIN_AWAY -> "not read aloud, the captain was away";
            case DEMO_HOLDS -> "not read aloud, a demo held";
            case REPLY_WITHOUT_WORDS -> "not read aloud, the reply had no words to read";
            case ANOTHER_REPLY_BEING_READ -> "not read aloud, another reply was being read";
        };
    }

    static String kindsOf(List<TurnKind> kinds) {
        return kinds.isEmpty() ? "nothing" : kinds.stream().map(SpeechWords::kindOf).collect(Collectors.joining(", "));
    }

    public static String kindOf(TurnKind kind) {
        return switch (kind) {
            case TYPED -> "what the captain typed";
            case WORKER_NEEDS_YOU -> "a worker needs the captain";
            case WORKER_DONE -> "a worker is done";
            case OTHER_NEWS -> "other news";
            case FOLLOW_UP -> "the primary's own follow-ups";
            case UPKEEP -> "upkeep";
        };
    }
}
