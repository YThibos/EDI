package io.github.ythibos.edi.domain.dispatch;

import java.time.Instant;
import java.util.Objects;

public record Deferral(Instant at, String launchReason) {

    private static final String A_PLACE_CAME_FREE = "a worker place on its project came free";

    public Deferral {
        Objects.requireNonNull(at, "A deferral records when it began.");
        launchReason = Objects.requireNonNullElse(launchReason, A_PLACE_CAME_FREE);
    }

    public static Deferral untilAPlaceComesFree(Instant at) {
        return new Deferral(at, A_PLACE_CAME_FREE);
    }
}
