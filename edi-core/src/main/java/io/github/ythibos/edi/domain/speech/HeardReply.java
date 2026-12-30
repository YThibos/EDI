package io.github.ythibos.edi.domain.speech;

import java.time.Instant;
import java.util.Objects;

public record HeardReply(Instant at, Hearing hearing) {

    public HeardReply {
        Objects.requireNonNull(at, "A reply is judged at some time.");
        Objects.requireNonNull(hearing, "A reply is either handed to speech or kept silent for a reason.");
    }
}
