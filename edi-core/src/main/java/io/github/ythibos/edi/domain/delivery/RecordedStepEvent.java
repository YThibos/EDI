package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;

import io.github.ythibos.edi.domain.event.DomainEvent;

public record RecordedStepEvent(Instant at, DomainEvent event) {
}
