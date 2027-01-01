package io.github.ythibos.edi.application.lifecycle;

import java.time.Instant;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.port.Clock;

@Component
public class CoreStart {

    private final Instant at;

    public CoreStart(Clock clock) {
        this.at = clock.now();
    }

    public boolean isAfter(Instant moment) {
        return at.isAfter(moment);
    }
}
