package io.github.ythibos.edi.domain.delivery;

import java.util.Objects;

public record FailedCheckLog(CheckOnTheHead check, String log) {

    public FailedCheckLog {
        Objects.requireNonNull(check, "A failed log belongs to its check.");
        Objects.requireNonNull(log, "A failed check has a log, or none the forge keeps.");
    }

    public static FailedCheckLog keptElsewhere(CheckOnTheHead check) {
        return new FailedCheckLog(check, "");
    }
}
