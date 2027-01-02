package io.github.ythibos.edi.domain.speech;

public enum Hearing {
    HANDED_TO_SPEECH,
    SPEECH_OFF,
    KIND_NOT_CHOSEN,
    CAPTAIN_QUIET,
    CAPTAIN_AWAY,
    DEMO_HOLDS,
    REPLY_WITHOUT_WORDS,
    ANOTHER_REPLY_BEING_READ;

    public boolean isHandedToSpeech() {
        return this == HANDED_TO_SPEECH;
    }
}
