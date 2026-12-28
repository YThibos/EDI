package io.github.ythibos.edi.domain.speech;

import java.time.Instant;
import java.util.Objects;

import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.primary.TurnStop;

public record SpeechSettings(boolean on, SpokenTurns spoken) {

    public SpeechSettings {
        Objects.requireNonNull(spoken, "Speech knows which turns it speaks.");
    }

    public boolean speaksTheReplyOf(TurnStop stop, Presence presence, Instant now) {
        return on && stop.endsAReplyOfThePrimary() && spoken.include(stop) && presence.hearsSpeechAt(now);
    }
}
