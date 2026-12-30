package io.github.ythibos.edi.domain.speech;

import java.time.Instant;
import java.util.Objects;

import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.primary.TurnStop;

public record SpeechSettings(boolean on, SpokenTurns spoken, Delivery delivery) {

    public SpeechSettings {
        Objects.requireNonNull(spoken, "Speech knows which turns it speaks.");
        Objects.requireNonNull(delivery, "Speech knows how it delivers a text.");
    }

    public Hearing hearingOf(TurnStop stop, Presence presence, Instant now) {
        if (!on) {
            return Hearing.SPEECH_OFF;
        }
        return spoken.include(stop) ? hearingWhile(presence, now) : Hearing.TURN_NOT_TYPED;
    }

    private static Hearing hearingWhile(Presence presence, Instant now) {
        if (presence.demoHoldsAt(now)) {
            return Hearing.DEMO_HOLDS;
        }
        return switch (presence.mode()) {
            case PRESENT -> Hearing.HANDED_TO_SPEECH;
            case QUIET -> Hearing.CAPTAIN_QUIET;
            case AWAY -> Hearing.CAPTAIN_AWAY;
        };
    }
}
