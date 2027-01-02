package io.github.ythibos.edi.domain.delivery;

import java.util.Objects;

public record CheckOnTheHead(String name, String outcome, String link) {

    public CheckOnTheHead {
        Objects.requireNonNull(name, "A check has a name.");
        Objects.requireNonNull(outcome, "A check has an outcome, or is still running.");
        Objects.requireNonNull(link, "A check has a link, or none to give.");
    }
}
