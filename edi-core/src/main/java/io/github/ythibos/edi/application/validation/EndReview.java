package io.github.ythibos.edi.application.validation;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.TokenUsage;

@Service
public class EndReview {

    private final ReviewerStore reviewers;
    private final ValidationStore validations;
    private final FinishedStages finishedStages;
    private final PinnedWorktrees worktrees;
    private final WorkerRuntime runtime;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public EndReview(ReviewerStore reviewers, ValidationStore validations, FinishedStages finishedStages, PinnedWorktrees worktrees,
            WorkerRuntime runtime, Clock clock, TransactionTemplate transaction) {
        this.reviewers = reviewers;
        this.validations = validations;
        this.finishedStages = finishedStages;
        this.worktrees = worktrees;
        this.runtime = runtime;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void closeTheReviewer(Reviewer reviewer) {
        runtime.close(reviewer.window());
        TokenUsage spent = spentBy(reviewer);
        transaction.executeWithoutResult(_ -> endedIfReviewing(reviewer, spent));
        worktrees.discardOnceSettled(reviewer.validation());
    }

    public void failAsNotRun(Reviewer reviewer, String why) {
        runtime.close(reviewer.window());
        TokenUsage spent = spentBy(reviewer);
        transaction.executeWithoutResult(_ -> {
            if (endedIfReviewing(reviewer, spent)) {
                reviewCouldNotRun(validations.get(reviewer.validation()), why);
            }
        });
        worktrees.discardOnceSettled(reviewer.validation());
    }

    private TokenUsage spentBy(Reviewer reviewer) {
        return runtime.tokensSpentIn(reviewer.transcript(), reviewer.launchedAt());
    }

    private boolean endedIfReviewing(Reviewer reviewer, TokenUsage spent) {
        Optional<Reviewer> reviewing = reviewers.reviewingOf(reviewer.validation());
        reviewing.ifPresent(current -> reviewers.update(current.ended(spent, clock.now())));
        return reviewing.isPresent();
    }

    private void reviewCouldNotRun(Validation validation, String why) {
        if (validation.isRunning() && validation.review().isRunning()) {
            finishedStages.recorded(validation.withStage(validation.review().couldNotRun(why)), StageName.REVIEW);
        }
    }
}
