package io.github.ythibos.edi.domain.validation;

import io.github.ythibos.edi.domain.delivery.Delivery;

public enum ChecksVerdict {
    HEAD_AWAITED,
    CHECKS_AWAITED,
    MERGEABILITY_AWAITED,
    READY_FOR_REVIEW,
    FAILING,
    SKIPPED,
    WITHOUT_ITS_RELEASE_LABEL,
    CONFLICTING,
    NO_LONGER_OPEN;

    public static ChecksVerdict on(Delivery request, String publishedHead, ChecksRule rule) {
        if (!request.isOpen()) {
            return NO_LONGER_OPEN;
        }
        if (!publishedHead.equals(request.headCommit())) {
            return HEAD_AWAITED;
        }
        if (request.conflictsWithItsTarget()) {
            return CONFLICTING;
        }
        return onTheChecksOf(request, rule);
    }

    private static ChecksVerdict onTheChecksOf(Delivery request, ChecksRule rule) {
        if (rule.isFailedBy(request)) {
            return FAILING;
        }
        if (rule.isFailedByTheSkippedPipelineOf(request)) {
            return SKIPPED;
        }
        if (rule.stillAwaitsTheChecksOf(request)) {
            return CHECKS_AWAITED;
        }
        if (!request.isMergeable()) {
            return MERGEABILITY_AWAITED;
        }
        return rule.missesAReleaseLabelOn(request) ? WITHOUT_ITS_RELEASE_LABEL : READY_FOR_REVIEW;
    }
}
