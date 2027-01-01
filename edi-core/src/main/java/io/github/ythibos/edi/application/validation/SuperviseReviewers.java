package io.github.ythibos.edi.application.validation;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.machine.MachineBoot;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.lifecycle.CoreStart;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerParked;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerResumed;
import io.github.ythibos.edi.domain.validation.CutOff;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ShadowValidation;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.Keystroke;
import io.github.ythibos.edi.domain.worker.LimitStop;
import io.github.ythibos.edi.domain.worker.PaneState;

@Service
public class SuperviseReviewers {

    private static final Logger LOG = LoggerFactory.getLogger(SuperviseReviewers.class);

    private final ReviewerStore reviewers;
    private final ValidationStore validations;
    private final EndReview endReview;
    private final PinnedWorktrees worktrees;
    private final WorkerRuntime runtime;
    private final MachineBoot boot;
    private final CoreStart coreStart;
    private final MachineProfile machine;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final Set<ValidationId> shadowsEnded = ConcurrentHashMap.newKeySet();

    public SuperviseReviewers(ReviewerStore reviewers, ValidationStore validations, EndReview endReview, PinnedWorktrees worktrees, WorkerRuntime runtime,
            MachineBoot boot, CoreStart coreStart, MachineProfile machine, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.reviewers = reviewers;
        this.validations = validations;
        this.endReview = endReview;
        this.worktrees = worktrees;
        this.runtime = runtime;
        this.boot = boot;
        this.coreStart = coreStart;
        this.machine = machine;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void endTheShadowsLeftOpen() {
        transaction.execute(_ -> validations.leftOpenInShadow()).stream().filter(shadow -> shadowsEnded.add(shadow.id())).forEach(this::endTheShadow);
    }

    public void supervise() {
        transaction.execute(_ -> reviewers.reviewing()).forEach(this::supervised);
    }

    private void endTheShadow(ShadowValidation shadow) {
        try {
            Optional<Reviewer> reviewer = transaction.execute(_ -> reviewers.reviewingInShadowOf(shadow.id()));
            reviewer.map(Reviewer::window).ifPresent(runtime::close);
            worktrees.discardTheShadow(shadow);
            reviewer.ifPresent(endReview::recordTheShadowReviewerEnded);
        } catch (RuntimeException failed) {
            LOG.warn("Shadow validation {} could not be ended, and the next start of the core tries again: {}", shadow.id().value(), failed.getMessage());
        }
    }

    private void supervised(Reviewer reviewer) {
        Validation validation = transaction.execute(_ -> validations.get(reviewer.validation()));
        if (!validation.isRunning()) {
            endReview.closeTheReviewer(reviewer);
        } else if (lostItsCore(reviewer)) {
            endReview.cutOff(reviewer, CutOff.byARestartOfTheCore(reviewer.kind()));
        } else if (!sessionLives(reviewer)) {
            endReview.failAsNotRun(reviewer, sessionLost(reviewer));
        } else if (reviewer.isParked()) {
            resumeOnceDue(validation, reviewer);
        } else {
            limitStopOf(reviewer).ifPresentOrElse(stop -> park(validation, stop), () -> cutOffOnceSilent(reviewer));
        }
    }

    private boolean lostItsCore(Reviewer reviewer) {
        return coreStart.isAfter(reviewer.turnStartedAt()) && !(sessionLives(reviewer) && standsOnAUsageLimit(reviewer));
    }

    private boolean standsOnAUsageLimit(Reviewer reviewer) {
        return reviewer.isParked() || limitStopOf(reviewer).isPresent();
    }

    private boolean sessionLives(Reviewer reviewer) {
        return !reviewer.wasLaunchedBefore(boot.current()) && runtime.isRunning(reviewer.window());
    }

    private static String sessionLost(Reviewer reviewer) {
        return "the " + reviewer.kind().session() + " ended before it reported";
    }

    private void resumeOnceDue(Validation validation, Reviewer reviewer) {
        if (reviewer.isDueToResume(clock.now())) {
            resume(validation, reviewer);
        }
    }

    private void resume(Validation validation, Reviewer reviewer) {
        PaneState pane = runtime.peek(reviewer.window()).state();
        if (pane.acceptsALine()) {
            runtime.press(reviewer.window(), Keystroke.line(carryOn(reviewer)));
        }
        if (pane.acceptsALine() || pane == PaneState.BUSY) {
            recordTheResume(validation, clock.now());
        } else {
            cutOffOnceSilent(reviewer);
        }
    }

    private void cutOffOnceSilent(Reviewer reviewer) {
        Duration silence = reviewer.silenceAt(clock.now(), runtime.lastWrittenIn(reviewer.transcript()));
        if (silence.compareTo(machine.supervision().reviewerSilentAfter()) > 0) {
            endReview.cutOff(reviewer, CutOff.bySilence(reviewer.kind(), silence));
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
