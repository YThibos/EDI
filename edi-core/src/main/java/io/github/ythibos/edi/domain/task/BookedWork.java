package io.github.ythibos.edi.domain.task;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

public record BookedWork(Duration spent, Instant workedUntil) {

    public BookedWork {
        Objects.requireNonNull(spent, "Booked work says how long it was.");
        Objects.requireNonNull(workedUntil, "Booked work says up to when it was measured.");
    }
}
