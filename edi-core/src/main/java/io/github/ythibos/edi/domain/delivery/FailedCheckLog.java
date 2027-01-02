package io.github.ythibos.edi.domain.delivery;

import java.util.Objects;

public record FailedCheckLog(CheckOnTheHead check, String log, String whyNone) {

    public FailedCheckLog {
        Objects.requireNonNull(check, "A failed log belongs to its check.");
        Objects.requireNonNull(log, "A failed check has a log, or the reason there is none.");
        Objects.requireNonNull(whyNone, "A failed check without a log says why.");
    }

    public static FailedCheckLog of(CheckOnTheHead check, String log) {
        return log.isEmpty() ? keptElsewhere(check) : new FailedCheckLog(check, log, "");
    }

    public static FailedCheckLog keptElsewhere(CheckOnTheHead check) {
        return new FailedCheckLog(check, "", "The forge keeps no log of it; its link tells more.");
    }

    public static FailedCheckLog notGiven(CheckOnTheHead check, String answer) {
        return new FailedCheckLog(check, "", "The forge gave no log of it: " + answer + "\nWhile a run is still going its logs may not be there yet, so ask"
                + " again once it is complete.");
    }

    public boolean isThere() {
        return !log.isEmpty();
    }
}
