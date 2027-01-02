package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;

public record MetFact(String fact, String shownBy, Instant at) implements StepEvidence {
}
