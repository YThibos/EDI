package io.github.ythibos.edi.domain.validation;

import io.github.ythibos.edi.domain.delivery.Delivery;

public enum ChecksVerdict {
    AWAITED,
    READY_FOR_REVIEW,
    FAILING,
    CONFLICTING,
    NO_LONGER_OPEN;

    public static ChecksVerdict on(Delivery request, String publishedHead, boolean ciRuns) {
        if (!request.isOpen()) {
            return NO_LONGER_OPEN;
        }
        if (!publishedHead.equals(request.headCommit())) {
            return AWAITED;
        }
        if (request.conflictsWithItsTarget()) {
            return CONFLICTING;
        }
        if (ciRuns && request.checksFailed()) {
            return FAILING;
        }
        return request.isMergeable() && passedTheChecksItRuns(request, ciRuns) ? READY_FOR_REVIEW : AWAITED;
    }

    private static boolean passedTheChecksItRuns(Delivery request, boolean ciRuns) {
        return !ciRuns || request.checksPassed();
    }
}
