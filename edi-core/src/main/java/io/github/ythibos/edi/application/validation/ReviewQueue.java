package io.github.ythibos.edi.application.validation;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.task.TaskPriorities;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.AwaitedReview;
import io.github.ythibos.edi.domain.validation.ReviewAtWork;
import io.github.ythibos.edi.domain.validation.ReviewWait;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.Worker;

@Component
public class ReviewQueue {

    private final ValidationStore validations;
    private final ReviewerStore reviewers;
    private final WorkerStore workers;
    private final TaskPriorities priorities;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final Comparator<AwaitedReview> inTurn;

    public ReviewQueue(ValidationStore validations, ReviewerStore reviewers, WorkerStore workers, TaskPriorities priorities, Clock clock,
            TransactionTemplate transaction) {
        this.validations = validations;
        this.reviewers = reviewers;
        this.workers = workers;
        this.priorities = priorities;
        this.clock = clock;
        this.transaction = transaction;
        this.inTurn = Comparator.comparing((AwaitedReview awaited) -> priorities.of(awaited.task()))
                .thenComparing(AwaitedReview::queuedSince)
                .thenComparingLong(awaited -> awaited.validation().id().value());
    }

    public void readThePriorities() {
        List<TaskId> waiting = waiting().stream().map(AwaitedReview::task).distinct().toList();
        if (waiting.size() > 1) {
            priorities.read(waiting);
        }
    }

    public Optional<AwaitedReview> nextInTurn() {
        return !atWork().isEmpty() || aWorkerStandsOnTheUsageLimit() ? Optional.empty() : waiting().stream().findFirst();
    }

    public List<ReviewAtWork> atWork() {
        return transaction.execute(_ -> reviewers.reviewing().stream()
                .map(reviewer -> new ReviewAtWork(validations.get(reviewer.validation()), reviewer))
                .toList());
    }

    public Optional<ReviewWait> waitOf(ValidationId validation) {
        List<AwaitedReview> waiting = waiting();
        return waiting.stream().filter(awaited -> awaited.validation().id().equals(validation)).findFirst()
                .map(awaited -> new ReviewWait(awaited.kind(), awaited.waitingSince(), aheadOf(awaited, waiting), aWorkerStandsOnTheUsageLimit()));
    }

    private List<AwaitedReview> waiting() {
        return transaction.execute(_ -> Stream.concat(awaitingAReader(), awaitingAnEndToEndSession()).sorted(inTurn).toList());
    }

    private Stream<AwaitedReview> awaitingAReader() {
        return reviewers.awaitingTheirReviewer().stream().map(validations::get).map(validation -> awaited(validation, ReviewerKind.READER));
    }

    private Stream<AwaitedReview> awaitingAnEndToEndSession() {
        return validations.verifying().stream().map(validations::get)
                .filter(validation -> validation.verify().awaitsItsEndToEndSession() && !validation.isInItsReview())
                .filter(validation -> reviewers.latestOf(validation.id(), ReviewerKind.END_TO_END).filter(session -> !session.wasCutOff()).isEmpty())
                .map(validation -> awaited(validation, ReviewerKind.END_TO_END));
    }

    private AwaitedReview awaited(Validation validation, ReviewerKind kind) {
        return new AwaitedReview(validation, kind, reviewers.latestOf(validation.id(), kind).map(Reviewer::endedAt),
                reviewers.latestOf(validation.id(), ReviewerKind.READER).map(Reviewer::endedAt));
    }

    private boolean aWorkerStandsOnTheUsageLimit() {
        Instant now = clock.now();
        return transaction.execute(_ -> workers.serving()).stream().map(Worker::limitPark)
                .anyMatch(park -> park != null && park.limit().holdsAt(now));
    }

    private List<Validation> aheadOf(AwaitedReview awaited, List<AwaitedReview> waiting) {
        return Stream.concat(atWork().stream().map(ReviewAtWork::validation),
                waiting.stream().takeWhile(other -> !other.equals(awaited)).map(AwaitedReview::validation)).toList();
    }
}
