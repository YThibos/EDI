package io.github.ythibos.edi.application.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.visor.Expression;

class AnswerToTheMoodTest {

    private static final Map<Mood, Expression> ANSWERS = Map.of(
            Mood.AFFECTIONATE, Expression.SMILE, Mood.PLEASED, Expression.SMILE,
            Mood.TEASING, Expression.SMIRK, Mood.JOKING, Expression.SMIRK,
            Mood.LET_DOWN, Expression.SERIOUS, Mood.SAD, Expression.SERIOUS);

    private final AnswerToTheMood answer = new AnswerToTheMood();

    @ParameterizedTest
    @EnumSource
    void answersTheMoodsItHasAnExpressionForAndNoOther(Mood mood) {
        assertThat(mood.signs()).isNotEmpty()
                .allSatisfy(sign -> assertThat(answer.to("That lamp " + sign).stream()).containsExactlyElementsOf(Stream.ofNullable(ANSWERS.get(mood)).toList()));
    }

    @Test
    void answersNoMessageWithoutAMood() {
        assertThat(answer.to("Fit the lamp.")).isEmpty();
    }
}
