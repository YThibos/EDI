package io.github.ythibos.edi.application.validation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.access.Tokens;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.worker.HookAnswer;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.ReviewHistory;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ReportReview {

    private final ReviewerStore reviewers;
    private final ValidationStore validations;
    private final FinishedStages finishedStages;
    private final PinnedWorktrees worktrees;
    private final EndReview endReview;
    private final WorkerRuntime runtime;
    private final ValidationToTheWorker toTheWorker;
    private final JsonMapper json;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ReportReview(ReviewerStore reviewers, ValidationStore validations, FinishedStages finishedStages, PinnedWorktrees worktrees,
            EndReview endReview, WorkerRuntime runtime, ValidationToTheWorker toTheWorker, JsonMapper json, Clock clock,
            TransactionTemplate transaction) {
        this.reviewers = reviewers;
        this.validations = validations;
        this.finishedStages = finishedStages;
        this.worktrees = worktrees;
        this.endReview = endReview;
        this.runtime = runtime;
        this.toTheWorker = toTheWorker;
        this.json = json;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Optional<Reviewer> reviewingWithToken(String presented) {
        return transaction.execute(_ -> reviewers.reviewingWithToken(Tokens.digestOf(presented)));
    }

    public HookAnswer sessionSeen(ValidationId validation, String transcript) {
        if (transcript != null) {
            transaction.executeWithoutResult(_ -> reviewers.reviewingOf(validation)
                    .filter(reviewer -> !transcript.equals(reviewer.transcript()))
                    .ifPresent(reviewer -> reviewers.update(reviewer.withTranscript(transcript))));
        }
        return HookAnswer.PROCEED;
    }

    public HookAnswer stopping(ValidationId validation) {
        return transaction.execute(_ -> reviewers.reviewingOf(validation)).map(this::answerTheStopOf).orElse(HookAnswer.PROCEED);
    }

    public HookAnswer stopFailed(ValidationId validation, String error, String transcript) {
        transaction.execute(_ -> reviewers.reviewingOf(validation))
                .filter(reviewer -> !stoppedOnAUsageLimit(reviewer, transcript))
                .ifPresent(reviewer -> endReview.failAsNotRun(reviewer, stoppedOnAnError(reviewer, error)));
        return HookAnswer.PROCEED;
    }

    public Validation report(ValidationId id, String report) {
        Reviewer reviewer = reviewingOf(id);
        List<Finding> findings = ReviewReport.findingsIn(report, json).stream().map(reviewer::judged).toList();
        TokenUsage spent = runtime.tokensSpentIn(reviewer.transcript(), reviewer.launchedAt());
        Validation reviewed = transaction.execute(_ -> recorded(id, findings, spent));
        runtime.close(reviewer.window());
        worktrees.discardOnceNoLongerRead(id);
        toTheWorker.tellAfter(reviewed, reviewer.kind().stage());
        return reviewed;
    }

    private HookAnswer answerTheStopOf(Reviewer reviewer) {
        if (!reviewer.mayStillBeToldToReport()) {
            endReview.failAsNotRun(reviewer, stoppedWithoutAReport(reviewer));
            return HookAnswer.PROCEED;
        }
        transaction.executeWithoutResult(_ -> reviewers.reviewingOf(reviewer.validation()).ifPresent(current -> reviewers.update(current.refusedAStop())));
        return HookAnswer.blockTheStop(reportBeforeStopping(reviewer));
    }

    private static String stoppedWithoutAReport(Reviewer reviewer) {
        return "the " + reviewer.kind().words() + " stopped without a report " + (Reviewer.STOPS_REFUSED_AT_MOST + 1) + " times, though told to report"
                + " each time";
    }

    private static String reportBeforeStopping(Reviewer reviewer) {
        return "Your " + reviewer.kind().work() + " is over only once you report it: run edi review report --findings - with your findings, or with"
                + " {\"findings\": []} when you found nothing.";
    }

    private boolean stoppedOnAUsageLimit(Reviewer reviewer, String transcript) {
        return runtime.usageLimitStopIn(Objects.requireNonNullElse(transcript, reviewer.transcript()), reviewer.turnStartedAt()).isPresent();
    }

    private static String stoppedOnAnError(Reviewer reviewer, String error) {
        return "the " + reviewer.kind().words() + "'s session stopped on an error before it reported: " + Objects.requireNonNullElse(error, "unknown");
    }

    private Reviewer reviewingOf(ValidationId id) {
        return transaction.execute(_ -> reviewers.reviewingOf(id)).orElseThrow(() -> reviewIsOver(id));
    }

    private static Refusal reviewIsOver(ValidationId id) {
        return new Refusal(Rule.REVIEW_REPORT, "The review of " + id + " is over, so it takes no report.");
    }

    private Validation recorded(ValidationId id, List<Finding> findings, TokenUsage spent) {
        Validation validation = validations.get(id);
        Reviewer reviewer = reviewers.reviewingOf(id).orElseThrow(() -> reviewIsOver(id));
        ValidationStage judged = validation.judgedBy(reviewer.kind());
        if (!validation.isRunning() || !judged.isRunning()) {
            throw reviewIsOver(id);
        }
        requireADismissalForEachFindingRaisedAgain(findings, ReviewHistory.before(id, validations.of(validation.task())));
        reviewers.update(reviewer.reported(spent, clock.now()));
        return finishedStages.recorded(validation.withStage(judged.reviewed(findings)), reviewer.kind().stage());
    }

    private static void requireADismissalForEachFindingRaisedAgain(List<Finding> findings, ReviewHistory history) {
        IntStream.range(0, findings.size())
                .filter(index -> findings.get(index).raisedAgainAfter() != null)
                .filter(index -> history.dismissal(findings.get(index).raisedAgainAfter()).isEmpty())
                .findFirst()
                .ifPresent(index -> {
                    throw new Refusal(Rule.REVIEW_REPORT, "The review report is refused: findings[" + index + "].raisedAgain names "
                            + findings.get(index).raisedAgainAfter().text() + ", which no earlier round dismissed; leave it out for a finding raised"
                            + " for the first time.");
                });
    }
}
