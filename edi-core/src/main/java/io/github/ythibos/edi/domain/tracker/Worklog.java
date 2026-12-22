package io.github.ythibos.edi.domain.tracker;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.Objects;

public record Worklog(Duration spent, ZonedDateTime started, String comment) {

    public Worklog {
        Objects.requireNonNull(started, "A worklog says when its work started.");
        Objects.requireNonNull(comment, "A worklog names the work it books.");
        if (spent == null || !spent.isPositive() || spent.toSecondsPart() != 0 || spent.toNanosPart() != 0) {
            throw new IllegalArgumentException("A worklog books whole minutes of work, not " + spent + ".");
        }
    }

    public long minutes() {
        return spent.toMinutes();
    }
}
