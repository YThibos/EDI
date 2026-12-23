package io.github.ythibos.edi.application.fleet;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

public record WaitsOn(Party party, String name, Instant since) {

    public static final Duration STALE_AFTER = Duration.ofDays(1);

    public WaitsOn {
        Objects.requireNonNull(party, "A card waits on the captain, a worker, someone outside or nobody.");
        Objects.requireNonNull(since, "A card waits from a moment.");
        if ((party == Party.OUTSIDE) != (name != null)) {
            throw new IllegalArgumentException("Only a wait on someone outside names who it waits on.");
        }
    }

    public static WaitsOn theCaptain(Instant since) {
        return new WaitsOn(Party.CAPTAIN, null, since);
    }

    public static WaitsOn aWorker(Instant since) {
        return new WaitsOn(Party.WORKER, null, since);
    }

    public static WaitsOn someoneOutside(String name, Instant since) {
        return new WaitsOn(Party.OUTSIDE, name, since);
    }

    public static WaitsOn nobody(Instant since) {
        return new WaitsOn(Party.NOBODY, null, since);
    }

    public boolean isStaleAt(Instant now) {
        return party == Party.NOBODY && Duration.between(since, now).compareTo(STALE_AFTER) > 0;
    }

    public enum Party {
        CAPTAIN,
        WORKER,
        OUTSIDE,
        NOBODY;

        public String word() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
