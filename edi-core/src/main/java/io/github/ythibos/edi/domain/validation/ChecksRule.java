package io.github.ythibos.edi.domain.validation;

import java.util.Optional;

import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;

public record ChecksRule(boolean ciRuns, boolean skippedPipelinePasses, Optional<ReleaseLabels> releaseLabels) {

    boolean isFailedBy(Delivery request) {
        return ciRuns && request.checksFailed();
    }

    boolean isFailedByTheSkippedPipelineOf(Delivery request) {
        return ciRuns && request.checksSkipped() && !skippedPipelinePasses;
    }

    boolean stillAwaitsTheChecksOf(Delivery request) {
        return ciRuns && !request.checksPassed() && !request.checksSkipped();
    }

    boolean missesAReleaseLabelOn(Delivery request) {
        return releaseLabels.filter(request::lacksOneOf).isPresent();
    }
}
