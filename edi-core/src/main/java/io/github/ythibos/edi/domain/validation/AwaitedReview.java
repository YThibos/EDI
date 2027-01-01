package io.github.ythibos.edi.domain.validation;

import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.task.TaskId;

public record AwaitedReview(Validation validation, ReviewerKind kind, Optional<Instant> cutOffAt, Optional<Instant> readAt) {

    public AwaitedReview {
        Objects.requireNonNull(validation, "An awaited review is the review of a validation.");
        Objects.requireNonNull(kind, () -> "The awaited review of " + validation.id() + " reads the change or runs it end to end.");
    }

    public TaskId task() {
        return validation.task();
    }

    public Instant queuedSince() {
        return cutOffAt.orElse(validation.started());
    }

    public Instant waitingSince() {
        return cutOffAt.orElseGet(this::couldStartAt);
    }

    private Instant couldStartAt() {
        return kind.runsTheChange() ? onceItsCommandsAndItsReviewEnded() : validation.started();
    }

    private Instant onceItsCommandsAndItsReviewEnded() {
        return Stream.concat(validation.verify().commandsEndedAt().stream(), readAt.stream()).max(Comparator.naturalOrder()).orElse(validation.started());
    }
}
