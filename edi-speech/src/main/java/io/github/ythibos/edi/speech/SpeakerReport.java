package io.github.ythibos.edi.speech;

import java.util.Locale;

record SpeakerReport(State state, String words, int spoken) {

    static SpeakerReport of(RecitalEnd end, int spoken) {
        return switch (end.kind()) {
            case FINISHED, STOPPED -> new SpeakerReport(State.IDLE, "", spoken);
            case DROPPED -> new SpeakerReport(State.DROPPED, end.words(), spoken);
            case FAILED -> new SpeakerReport(State.FAILED, end.words(), spoken);
        };
    }

    static SpeakerReport speaking(int spoken) {
        return new SpeakerReport(State.SPEAKING, "", spoken);
    }

    enum State {
        IDLE,
        SPEAKING,
        DROPPED,
        FAILED;

        String word() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
