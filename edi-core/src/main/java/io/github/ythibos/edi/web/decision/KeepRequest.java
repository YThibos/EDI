package io.github.ythibos.edi.web.decision;

import static io.github.ythibos.edi.web.RequestValues.required;

import io.github.ythibos.edi.domain.decision.DecisionNumber;

record KeepRequest(String despite) {

    DecisionNumber despiteTheAnswerTo() {
        return DecisionNumber.parse(required(despite, "despite"));
    }
}
