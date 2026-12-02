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
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.Keystroke;
import io.github.ythibos.edi.domain.worker.LimitStop;
import io.github.ythibos.edi.domain.worker.PaneState;

@Service
public class SuperviseReviewers {

    static final String RESUME = OperationalText.typed("Continue the review from where you stopped, and report it with edi review report");
    static final String SESSION_LOST = "the reviewer's session ended before it reported";

    private final ReviewerStore reviewers;
    private final ValidationStore validations;
    private final PinnedWorktrees worktrees;
    private final FinishedStages finishedStages;
    private final WorkerRuntime runtime;
    private final MachineBoot boot;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public SuperviseReviewers(ReviewerStore reviewers, ValidationStore validations, PinnedWorktrees worktrees, FinishedStages finishedStages,
            WorkerRuntime runtime, MachineBoot boot, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.reviewers = reviewers;
        this.validations = validations;
        this.worktrees = worktrees;
        this.finishedStages = finishedStages;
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
            closeTheReviewerOf(validation, reviewer);
        } else if (!sessionLives(reviewer)) {
            failTheReview(validation, reviewer);
        } else if (reviewer.isDueToResume(clock.now())) {
            resume(validation, reviewer);
        } else if (!reviewer.isParked()) {
            limitStopOf(reviewer).ifPresent(stop -> park(validation, reviewer, stop));
        }
    }

    private void closeTheReviewerOf(Validation validation, Reviewer reviewer) {
        runtime.close(reviewer.window());
        ended(reviewer);
        worktrees.discardOnceSettled(validation.id());
    }

    private void ended(Reviewer reviewer) {
        Reviewer ended = reviewer.ended(runtime.tokensSpentIn(reviewer.transcript(), reviewer.launchedAt()), clock.now());
        transaction.executeWithoutResult(_ -> reviewers.update(ended));
    }

    private boolean sessionLives(Reviewer reviewer) {
        return !reviewer.wasLaunchedBefore(boot.current()) && runtime.isRunning(reviewer.window());
    }

    private void failTheReview(Validation validation, Reviewer reviewer) {
        ended(reviewer);
        transaction.executeWithoutResult(_ -> {
            Validation current = validations.get(validation.id());
            if (current.isRunning()) {
                finishedStages.recorded(current.withStage(current.review().couldNotRun(SESSION_LOST)), StageName.REVIEW);
            }
        });
        worktrees.discardOnceSettled(validation.id());
    }

    private void resume(Validation validation, Reviewer reviewer) {
        PaneState pane = runtime.peek(reviewer.window()).state();
        if (pane.acceptsALine()) {
            runtime.press(reviewer.window(), Keystroke.line(RESUME));
        }
        if (pane.acceptsALine() || pane == PaneState.BUSY) {
            recordTheResume(validation, reviewer.resumed(clock.now()));
        }
    }

    private void recordTheResume(Validation validation, Reviewer resumed) {
        transaction.executeWithoutResult(_ -> {
            reviewers.update(resumed);
            events.record(new ReviewerResumed(validation, resumed), Actor.CORE, resumed.resumedAt());
        });
    }

    private Optional<LimitStop> limitStopOf(Reviewer reviewer) {
        return runtime.usageLimitStopIn(reviewer.transcript(), reviewer.turnStartedAt());
    }

    private void park(Validation validation, Reviewer reviewer, LimitStop stop) {
        Reviewer parked = reviewer.parkedOn(stop.limit(), stop.endedAt());
        Instant now = clock.now();
        transaction.executeWithoutResult(_ -> {
            reviewers.update(parked);
            events.record(new ReviewerParked(validation, parked), Actor.CORE, now);
        });
    }
}
