package io.github.ythibos.edi.domain.delivery;

import java.util.Optional;

import io.github.ythibos.edi.domain.delivery.StepStanding.FailedItsCheck;

public record OpenCheck(StepAfterLanding step, StepStanding standing, Optional<String> unreadableFact) {

    public Optional<StepCheck> failure() {
        return standing instanceof FailedItsCheck(StepCheck check) ? Optional.of(check) : Optional.empty();
    }
}
