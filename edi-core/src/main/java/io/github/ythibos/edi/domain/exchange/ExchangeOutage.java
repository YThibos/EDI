package io.github.ythibos.edi.domain.exchange;

import java.time.Instant;
import java.util.Objects;

public record ExchangeOutage(Instant since, String cause) {

    public ExchangeOutage {
        Objects.requireNonNull(since, "An outage of the exchange has a start.");
        cause = Objects.requireNonNullElse(cause, "").strip();
    }
}
