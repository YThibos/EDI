package io.github.ythibos.edi.domain.visor;

import static io.github.ythibos.edi.domain.visor.Expression.GLANCE;
import static io.github.ythibos.edi.domain.visor.Expression.PLEASED;
import static io.github.ythibos.edi.domain.visor.Expression.READING;
import static io.github.ythibos.edi.domain.visor.Expression.SERIOUS;
import static io.github.ythibos.edi.domain.visor.Expression.SMILE;
import static io.github.ythibos.edi.domain.visor.Expression.SMIRK;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class DueExpressionsTest {

    private static final Instant NOON = Instant.parse("2027-01-02T12:00:00Z");
    private static final Duration TEN_SECONDS = Duration.ofSeconds(10);

    @Test
    void showsAnExpressionUntilItsTimeHasPassed() {
        DueExpressions smiling = DueExpressions.none(NOON).with(SMILE, TEN_SECONDS);

        assertThat(smiling.onceItIs(NOON.plusMillis(9_999)).shown()).hasValue(SMILE);
        assertThat(smiling.onceItIs(NOON.plusMillis(9_999)).leftOfTheShown()).hasValue(Duration.ofMillis(1));
        assertThat(smiling.onceItIs(NOON.plusSeconds(10)).shown()).isEmpty();
        assertThat(smiling.onceItIs(NOON.plusSeconds(10)).leftOfTheShown()).isEmpty();
    }

    @Test
    void showsReadingThenSeriousThenTheAnswerThenTheEventsWhateverCameFirst() {
        DueExpressions due = DueExpressions.none(NOON).with(GLANCE, TEN_SECONDS).with(PLEASED, TEN_SECONDS).with(SMIRK, TEN_SECONDS)
                .with(SERIOUS, TEN_SECONDS).with(READING, Duration.ofSeconds(2));

        assertThat(IntStream.of(0, 2, 12, 22, 32).mapToObj(second -> due.onceItIs(NOON.plusSeconds(second)).shown().orElseThrow()))
                .containsExactly(READING, SERIOUS, SMIRK, PLEASED, GLANCE);
    }

    @Test
    void givesAnExpressionThatWasOvertakenTheRestOfItsTime() {
        DueExpressions overtaken = DueExpressions.none(NOON).with(PLEASED, TEN_SECONDS).onceItIs(NOON.plusSeconds(4)).with(SERIOUS, TEN_SECONDS);

        assertThat(overtaken.shown()).hasValue(SERIOUS);
        assertThat(overtaken.onceItIs(NOON.plusSeconds(14)).shown()).hasValue(PLEASED);
        assertThat(overtaken.onceItIs(NOON.plusSeconds(14)).leftOfTheShown()).hasValue(Duration.ofSeconds(6));
    }

    @Test
    void startsTheTimeOfAnExpressionAfreshWhenItIsDueAgainButGlancesOnce() {
        DueExpressions pleased = DueExpressions.none(NOON).with(PLEASED, TEN_SECONDS).onceItIs(NOON.plusSeconds(4)).with(PLEASED, TEN_SECONDS);
        DueExpressions glancing = DueExpressions.none(NOON).with(GLANCE, TEN_SECONDS).onceItIs(NOON.plusSeconds(4)).with(GLANCE, TEN_SECONDS);

        assertThat(pleased.leftOfTheShown()).hasValue(TEN_SECONDS);
        assertThat(glancing.leftOfTheShown()).hasValue(Duration.ofSeconds(6));
    }

    @Test
    void dropsTheAnswerToAnEarlierMessageAndNothingElse() {
        DueExpressions due = DueExpressions.none(NOON).with(SMILE, TEN_SECONDS).with(SMIRK, TEN_SECONDS).with(SERIOUS, TEN_SECONDS).with(GLANCE, TEN_SECONDS);

        assertThat(due.withoutTheAnswerToAnEarlierMessage().left()).containsOnlyKeys(SERIOUS, GLANCE);
    }

    @Test
    void neverGivesAnExpressionMoreTimeWhenTheClockIsSetBack() {
        DueExpressions smiling = DueExpressions.none(NOON).with(SMILE, TEN_SECONDS);

        assertThat(smiling.onceItIs(NOON.minusSeconds(60)).leftOfTheShown()).hasValue(TEN_SECONDS);
    }
}
