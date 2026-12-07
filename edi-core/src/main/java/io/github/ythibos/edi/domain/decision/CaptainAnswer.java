package io.github.ythibos.edi.domain.decision;

import java.time.Instant;

public record CaptainAnswer(String verbatim, OptionKey option, String interpretation, Instant answeredAt, AnswerChannel channel,
        DecisionNumber overtakenBy) {

    public CaptainAnswer {
        interpretation = interpretation.strip();
        if (verbatim.isBlank()) {
            throw new IllegalArgumentException("An answer records the captain's own words.");
        }
        if (option != null && overtakenBy != null) {
            throw new IllegalArgumentException("A decision closed as overtaken by " + overtakenBy + " chooses none of its options.");
        }
    }

    public CaptainAnswer(String verbatim, OptionKey option, String interpretation, Instant answeredAt, AnswerChannel channel) {
        this(verbatim, option, interpretation, answeredAt, channel, null);
    }

    public boolean choosesAnOption() {
        return option != null;
    }

    public boolean closesAsOvertaken() {
        return overtakenBy != null;
    }
}
