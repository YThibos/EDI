package io.github.ythibos.edi.application.validation;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewCutOff;
import io.github.ythibos.edi.domain.validation.CutOff;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.worker.TokenUsage;

@Service
public class EndReview {

    private final ReviewerStore reviewers;
    private final ValidationStore validations;
    private final FinishedStages finishedStages;
    private final PinnedWorktrees worktrees;
    private final WorkerRuntime runtime;
    private final ValidationToTheWorker toTheWorker;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public EndReview(ReviewerStore reviewers, ValidationStore validations, FinishedStages finishedStages, PinnedWorktrees worktrees,
            WorkerRuntime runtime, ValidationToTheWorker toTheWorker, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.reviewers = reviewers;
        this.validations = validations;
        this.finishedStages = finishedStages;
        this.worktrees = worktrees;
        this.runtime = runtime;
        this.toTheWorker = toTheWorker;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void closeTheReviewer(Reviewer reviewer) {
        runtime.close(reviewer.window());
        endedIfReviewing(reviewer);
        worktrees.discardOnceNoLongerRead(reviewer.validation());
    }

    public void recordTheShadowReviewerEnded(Reviewer reviewer) {
        TokenUsage spent = runtime.tokensSpentIn(reviewer.transcript(), reviewer.launchedAt());
        transaction.executeWithoutResult(_ -> reviewers.update(reviewer.ended(spent, clock.now())));
    }

    public void failAsNotRun(Reviewer reviewer, String why) {
        runtime.close(reviewer.window());
        endedIfReviewing(reviewer);
        couldNotRun(reviewer.validation(), reviewer.kind(), why);
    }

    public void cutOff(Reviewer reviewer, CutOff why) {
        runtime.close(reviewer.window());
        TokenUsage spent = runtime.tokensSpentIn(reviewer.transcript(), reviewer.launchedAt());
        transaction.execute(_ -> reviewers.reviewingOf(reviewer.validation()).map(current -> recordedCutOff(current.cutOff(why, spent, clock.now()))))
                .ifPresent(this::settle);
    }

    public void couldNotRun(ValidationId id, ReviewerKind reviewer, String why) {
        transaction.executeWithoutResult(_ -> recordNotRun(id, reviewer, why));
        worktrees.discardOnceNoLongerRead(id);
    }

    private ReviewCutOff recordedCutOff(Reviewer cutOff) {
        boolean startsAgain = !cutOff.fellSilent() || !anEarlierAttemptFellSilent(cutOff);
        reviewers.update(cutOff);
        ReviewCutOff recorded = new ReviewCutOff(validations.get(cutOff.validation()), cutOff, startsAgain);
        events.record(recorded, Actor.CORE, cutOff.endedAt());
        if (!startsAgain) {
            recordNotRun(cutOff.validation(), cutOff.kind(), cutOff.cutOff().reason() + ", as an earlier one had");
        }
        return recorded;
    }

    private boolean anEarlierAttemptFellSilent(Reviewer cutOff) {
        return reviewers.everyAttemptOf(cutOff.validation(), cutOff.kind()).stream().anyMatch(Reviewer::fellSilent);
    }

    private void settle(ReviewCutOff cutOff) {
        Reviewer reviewer = cutOff.reviewer();
        if (!cutOff.startsAgain()) {
            worktrees.discardOnceNoLongerRead(reviewer.validation());
            toTheWorker.tellItMayValidateAgain(cutOff.validation(), reviewer);
        } else if (reviewer.kind().runsTheChange()) {
            worktrees.discardSoItIsPinnedAfresh(reviewer.validation());
        }
    }

    private void recordNotRun(ValidationId id, ReviewerKind reviewer, String why) {
        Validation validation = validations.get(id);
        ValidationStage judged = validation.judgedBy(reviewer);
        if (validation.isRunning() && judged.isRunning()) {
            finishedStages.recorded(validation.withStage(judged.couldNotRun(why)), reviewer.stage());
        }
    }

    private void endedIfReviewing(Reviewer reviewer) {
        TokenUsage spent = runtime.tokensSpentIn(reviewer.transcript(), reviewer.launchedAt());
        transaction.executeWithoutResult(_ -> reviewers.reviewingOf(reviewer.validation())
                .ifPresent(current -> reviewers.update(current.ended(spent, clock.now()))));
    }
}
