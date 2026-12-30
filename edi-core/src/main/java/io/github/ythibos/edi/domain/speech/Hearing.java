package io.github.ythibos.edi.domain.speech;

public enum Hearing {
    HANDED_TO_SPEECH,
    SPEECH_OFF,
    TURN_NOT_TYPED,
    CAPTAIN_QUIET,
    CAPTAIN_AWAY,
    DEMO_HOLDS,
    REPLY_WITHOUT_WORDS;

    public boolean isHandedToSpeech() {
        return this == HANDED_TO_SPEECH;
    }
}
