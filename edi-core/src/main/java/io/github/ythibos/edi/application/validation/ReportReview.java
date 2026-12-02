package io.github.ythibos.edi.application.validation;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.access.Tokens;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.worker.HookAnswer;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.ReviewFindingsMessage;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ReportReview {

    private static final Logger LOG = LoggerFactory.getLogger(ReportReview.class);

    private final ReviewerStore reviewers;
    private final ValidationStore validations;
    private final FinishedStages finishedStages;
    private final PinnedWorktrees worktrees;
    private final WorkerRuntime runtime;
    private final SteerWorker steer;
    private final JsonMapper json;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ReportReview(ReviewerStore reviewers, ValidationStore validations, FinishedStages finishedStages, PinnedWorktrees worktrees,
            WorkerRuntime runtime, SteerWorker steer, JsonMapper json, Clock clock, TransactionTemplate transaction) {
        this.reviewers = reviewers;
        this.validations = validations;
        this.finishedStages = finishedStages;
        this.worktrees = worktrees;
        this.runtime = runtime;
        this.steer = steer;
        this.json = json;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Optional<Reviewer> reviewingWithToken(String presented) {
        return transaction.execute(_ -> reviewers.reviewingWithToken(Tokens.digestOf(presented)));
    }

    public HookAnswer sessionSeen(ValidationId validation, String transcript) {
        if (transcript != null) {
            transaction.executeWithoutResult(_ -> reviewers.latestOf(validation).filter(Reviewer::isReviewing)
                    .filter(reviewer -> !transcript.equals(reviewer.transcript()))
                    .ifPresent(reviewer -> reviewers.update(reviewer.withTranscript(transcript))));
        }
        return HookAnswer.PROCEED;
    }

    public Validation report(ValidationId id, String report) {
        Reviewer reviewer = reviewingOf(id);
        List<Finding> findings = ReviewReport.findingsIn(report, json).stream().map(reviewer::judged).toList();
        TokenUsage spent = runtime.tokensSpentIn(reviewer.transcript(), reviewer.launchedAt());
        Validation reviewed = transaction.execute(_ -> recorded(id, reviewer, findings, spent));
        runtime.close(reviewer.window());
        worktrees.discardOnceSettled(id);
        deliverToTheWorkerWhenOfRecord(reviewed);
        return reviewed;
    }

    private Reviewer reviewingOf(ValidationId id) {
        return transaction.execute(_ -> reviewers.latestOf(id)).filter(Reviewer::isReviewing)
                .orElseThrow(() -> new Refusal(Rule.REVIEW_REPORT, "The review of " + id + " is over, so it takes no report."));
    }

    private Validation recorded(ValidationId id, Reviewer reviewer, List<Finding> findings, TokenUsage spent) {
        Validation validation = validations.get(id);
        if (!validation.isRunning() || !validation.review().isRunning()) {
            throw new Refusal(Rule.REVIEW_REPORT, "The review of " + id + " is over, so it takes no report.");
        }
        reviewers.update(reviewer.reported(spent, clock.now()));
        return finishedStages.recorded(validation.withStage(validation.review().reviewed(findings)), StageName.REVIEW);
    }

    private void deliverToTheWorkerWhenOfRecord(Validation reviewed) {
        ReviewFindingsMessage message = new ReviewFindingsMessage(reviewed);
        if (!reviewed.isOfRecord() || !message.isDue()) {
            return;
        }
        try {
            steer.carryOn(reviewed.task(), message.text());
        } catch (RuntimeException undelivered) {
            LOG.warn("The findings of {} could not reach the worker of {}: {}", reviewed.id(), reviewed.task(), undelivered.getMessage());
        }
    }
}
