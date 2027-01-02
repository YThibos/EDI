package io.github.ythibos.edi.domain.speech;

import java.time.Instant;
import java.util.Objects;

import io.github.ythibos.edi.domain.primary.TurnKind;

public record HeardReply(Instant at, TurnKind kind, Hearing hearing) {

    public HeardReply {
        Objects.requireNonNull(at, "A reply is judged at some time.");
        Objects.requireNonNull(kind, "A reply is of the kind of its turn.");
        Objects.requireNonNull(hearing, "A reply is either handed to speech or kept silent for a reason.");
    }

    public boolean answersTheCaptain() {
        return kind == TurnKind.TYPED;
    }
}
