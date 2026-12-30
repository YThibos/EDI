package io.github.ythibos.edi.application.validation;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.machine.MachineBoot;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerParked;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerResumed;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.Keystroke;
import io.github.ythibos.edi.domain.worker.LimitStop;
import io.github.ythibos.edi.domain.worker.PaneState;

@Service
public class SuperviseReviewers {

    private final ReviewerStore reviewers;
    private final ValidationStore validations;
    private final EndReview endReview;
    private final WorkerRuntime runtime;
    private final MachineBoot boot;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SuperviseReviewers(ReviewerStore reviewers, ValidationStore validations, EndReview endReview, WorkerRuntime runtime, MachineBoot boot,
            EventLog events, Clock clock, TransactionTemplate transaction) {
        this.reviewers = reviewers;
        this.validations = validations;
        this.endReview = endReview;
        this.runtime = runtime;
        this.boot = boot;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void supervise() {
        transaction.execute(_ -> reviewers.reviewing()).forEach(this::supervised);
    }

    private void supervised(Reviewer reviewer) {
        Validation validation = transaction.execute(_ -> validations.get(reviewer.validation()));
        if (!validation.isRunning()) {
            endReview.closeTheReviewer(reviewer);
        } else if (!sessionLives(reviewer)) {
            endReview.failAsNotRun(reviewer, sessionLost(reviewer));
        } else if (reviewer.isDueToResume(clock.now())) {
            resume(validation, reviewer);
        } else if (!reviewer.isParked()) {
            limitStopOf(reviewer).ifPresent(stop -> park(validation, stop));
        }
    }

    private boolean sessionLives(Reviewer reviewer) {
        return !reviewer.wasLaunchedBefore(boot.current()) && runtime.isRunning(reviewer.window());
    }

    private static String sessionLost(Reviewer reviewer) {
        return "the " + reviewer.kind().words() + "'s session ended before it reported";
    }

    private void resume(Validation validation, Reviewer reviewer) {
        PaneState pane = runtime.peek(reviewer.window()).state();
        if (pane.acceptsALine()) {
            runtime.press(reviewer.window(), Keystroke.line(carryOn(reviewer)));
        }
        if (pane.acceptsALine() || pane == PaneState.BUSY) {
            recordTheResume(validation, clock.now());
        }
    }

    private static String carryOn(Reviewer reviewer) {
        return OperationalText.typed("Continue the " + reviewer.kind().work() + " from where you stopped, and report it with edi review report");
    }

    private void recordTheResume(Validation validation, Instant at) {
        transaction.executeWithoutResult(_ -> reviewers.reviewingOf(validation.id()).map(reviewer -> reviewer.resumed(at)).ifPresent(resumed -> {
            reviewers.update(resumed);
            events.record(new ReviewerResumed(validation, resumed), Actor.CORE, at);
        }));
    }

    private Optional<LimitStop> limitStopOf(Reviewer reviewer) {
        return runtime.usageLimitStopIn(reviewer.transcript(), reviewer.turnStartedAt());
    }

    private void park(Validation validation, LimitStop stop) {
        Instant now = clock.now();
        transaction.executeWithoutResult(_ -> reviewers.reviewingOf(validation.id()).map(reviewer -> reviewer.parkedOn(stop.limit(), stop.endedAt()))
                .ifPresent(parked -> {
                    reviewers.update(parked);
                    events.record(new ReviewerParked(validation, parked), Actor.CORE, now);
                }));
    }
}
