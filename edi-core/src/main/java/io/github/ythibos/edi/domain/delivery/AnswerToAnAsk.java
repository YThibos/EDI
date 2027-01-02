package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;

import io.github.ythibos.edi.domain.delivery.StepStanding.PutOff;
import io.github.ythibos.edi.domain.delivery.StepStanding.TheCaptainsToDo;
import io.github.ythibos.edi.domain.delivery.StepStanding.WordGiven;

public enum AnswerToAnAsk {
    DO_IT,
    MYSELF,
    NOT_NOW;

    public static AnswerToAnAsk named(String word) {
        return Arrays.stream(values())
                .filter(answer -> answer.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("An ask for the captain's word is answered with do-it, myself or not-now, not " + word + "."));
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    StepStanding standingSince(Instant at, StepStanding before) {
        return switch (this) {
            case DO_IT -> new WordGiven(at);
            case MYSELF -> new TheCaptainsToDo(at, before.beforeHisAnswer());
            case NOT_NOW -> new PutOff(at, before.beforeHisAnswer());
        };
    }
}
