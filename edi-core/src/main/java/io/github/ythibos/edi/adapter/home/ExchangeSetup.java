package io.github.ythibos.edi.adapter.home;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;

import io.github.ythibos.edi.domain.exchange.InstanceName;

public record ExchangeSetup(Path localClone, InstanceName own, Duration checkEvery) {

    public static final Duration CHECK_EVERY = Duration.ofMinutes(5);
    public static final Duration PATIENCE = Duration.ofSeconds(20);

    public ExchangeSetup {
        Objects.requireNonNull(localClone, "exchange.clone names the exchange's local clone.");
        Objects.requireNonNull(own, "exchange.ownBranch names this instance's own branch of the exchange.");
        if (!localClone.isAbsolute()) {
            throw new IllegalArgumentException("exchange.clone is \"" + localClone + "\", which is neither an absolute path nor one under ~/.");
        }
        if (checkEvery == null || !checkEvery.isPositive()) {
            throw new IllegalArgumentException("exchange.checkEvery holds " + checkEvery + ", and a check needs some time between two fetches.");
        }
    }
}
