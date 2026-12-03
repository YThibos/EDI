package io.github.ythibos.edi.domain.look;

import java.time.Instant;
import java.util.Objects;

public record CaptainsLook(LookSource source, Instant at) {

    public CaptainsLook {
        Objects.requireNonNull(source, "A look names what the captain looked at.");
        Objects.requireNonNull(at, "A look records when the captain looked.");
    }

    public CaptainsLook laterOf(CaptainsLook other) {
        return other.at.isAfter(at) ? other : this;
    }
}
