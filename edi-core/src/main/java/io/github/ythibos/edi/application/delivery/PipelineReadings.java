package io.github.ythibos.edi.application.delivery;

import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.delivery.PipelineReview;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.TokenUsage;

@Service
public class PipelineReadings {

    private final ValidationStore validations;
    private final ReviewerStore reviewers;
    private final TransactionTemplate transaction;

    public PipelineReadings(ValidationStore validations, ReviewerStore reviewers, TransactionTemplate transaction) {
        this.validations = validations;
        this.reviewers = reviewers;
        this.transaction = transaction;
    }

    public TokenUsage tokensSpentOn(Workplace workplace) {
        return Arrays.stream(ReviewerKind.values()).flatMap(kind -> reviewersOfRecord(workplace, kind).stream()).map(Reviewer::tokens)
                .reduce(TokenUsage.NONE, TokenUsage::plus);
    }

    public PipelineReview reviewOf(Workplace workplace) {
        return reviewOfRecord(reviewersOfRecord(workplace, ReviewerKind.READER).stream().filter(Reviewer::reported).toList());
    }

    private List<Reviewer> reviewersOfRecord(Workplace workplace, ReviewerKind kind) {
        return transaction.execute(_ -> validations.of(workplace.task().id()).stream()
                .flatMap(validation -> reviewers.everyAttemptOf(validation.id(), kind).stream())
                .toList());
    }

    private PipelineReview reviewOfRecord(List<Reviewer> reported) {
        if (reported.isEmpty()) {
            return PipelineReview.unknown();
        }
        Validation first = transaction.execute(_ -> validations.get(reported.getFirst().validation()));
        return new PipelineReview(reported.size(), first.review().findings().size());
    }
}
