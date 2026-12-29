package io.github.ythibos.edi;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

import io.github.ythibos.edi.domain.Refusal;

public class RefusedStartAnalyzer extends AbstractFailureAnalyzer<Refusal> {

    @Override
    protected FailureAnalysis analyze(Throwable failure, Refusal refused) {
        return new FailureAnalysis("EDI core does not start. " + refused.getMessage(), null, refused);
    }
}
