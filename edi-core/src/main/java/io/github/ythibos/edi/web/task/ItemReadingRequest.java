package io.github.ythibos.edi.web.task;

import java.util.List;

import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.dispatch.ItemReading;
import io.github.ythibos.edi.web.RequestValues;

record ItemReadingRequest(Boolean nothingOpen, List<String> asked) {

    ItemReading reading() {
        List<DecisionNumber> questions = RequestValues.each(asked, DecisionNumber::parse);
        if (foundNothingOpen() != questions.isEmpty()) {
            throw new IllegalArgumentException("A reading found nothing open, with --none, or names the questions it asked, with --asked.");
        }
        return new ItemReading(questions);
    }

    private boolean foundNothingOpen() {
        return Boolean.TRUE.equals(nothingOpen);
    }
}
