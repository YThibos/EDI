package io.github.ythibos.edi.domain.speech;

public enum Hearing {
    READ_ALOUD,
    SPEECH_OFF,
    TURN_NOT_TYPED,
    CAPTAIN_QUIET,
    CAPTAIN_AWAY,
    DEMO_HOLDS,
    REPLY_WITHOUT_WORDS;

    public boolean isReadAloud() {
        return this == READ_ALOUD;
    }
}
