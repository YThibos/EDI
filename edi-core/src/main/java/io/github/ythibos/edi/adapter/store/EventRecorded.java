package io.github.ythibos.edi.adapter.store;

import io.github.ythibos.edi.domain.event.DomainEvent;

public record EventRecorded(long sequence, DomainEvent event) {
}
