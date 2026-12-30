package io.github.ythibos.edi.application.delivery;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.port.Pipeline;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.delivery.PipelineReview;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationSetting;
import io.github.ythibos.edi.domain.worker.TokenUsage;

@Service
public class PipelineReadings {

    private final Pipeline pipeline;
    private final ValidationStore validations;
    private final ReviewerStore reviewers;
    private final TransactionTemplate transaction;

    public PipelineReadings(Pipeline pipeline, ValidationStore validations, ReviewerStore reviewers, TransactionTemplate transaction) {
        this.pipeline = pipeline;
        this.validations = validations;
        this.reviewers = reviewers;
        this.transaction = transaction;
    }

    public Optional<TokenUsage> tokensSpentOn(Workplace workplace) {
        if (validatedByEdi(workplace)) {
            return Optional.of(Arrays.stream(ReviewerKind.values()).flatMap(kind -> reviewersOfRecord(workplace, kind).stream()).map(Reviewer::tokens)
                    .reduce(TokenUsage.NONE, TokenUsage::plus));
        }
        return pipeline.tokensSpentOn(workplace.validatedBranch());
    }

    public PipelineReview reviewOf(Workplace workplace) {
        if (validatedByEdi(workplace)) {
            return reviewOfRecord(reviewersOfRecord(workplace, ReviewerKind.READER).stream().filter(Reviewer::reported).toList());
        }
        return pipeline.reviewOf(workplace.validatedBranch()).orElse(PipelineReview.unknown());
    }

    private static boolean validatedByEdi(Workplace workplace) {
        return workplace.project().validation() == ValidationSetting.EDI;
    }

    private List<Reviewer> reviewersOfRecord(Workplace workplace, ReviewerKind kind) {
        return transaction.execute(_ -> validations.of(workplace.task().id()).stream()
                .filter(Validation::isOfRecord)
                .flatMap(validation -> reviewers.latestOf(validation.id(), kind).stream())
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
