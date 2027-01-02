package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;

public sealed interface StepEvidence permits StepCheck, MetFact {

    Instant at();
}
