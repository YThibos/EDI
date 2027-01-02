package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NumberedCriteriaTest {

    @Test
    void readsEachNumberedCriterionWithTheLinesThatContinueIt() {
        NumberedCriteria criteria = NumberedCriteria.in("""
                The lamp is done when:

                1. The lamp lights
                   within a second.
                2. The switch dims it.
                """);

        assertThat(criteria.numbers()).containsExactly(1, 2);
        assertThat(criteria.wordingOf(1)).isEqualTo("The lamp lights within a second.");
        assertThat(criteria.wordingOf(2)).isEqualTo("The switch dims it.");
    }

    @Test
    void keepsAListInsideACriterionAsPartOfIt() {
        assertThat(NumberedCriteria.in("1. The lamp has:\n   - a shade\n   - a switch\n2. It lights.\n").wordings())
                .containsExactly("The lamp has: - a shade - a switch", "It lights.");
    }

    @Test
    void takesBulletedCriteriaAsNotNumbered() {
        assertThat(NumberedCriteria.in("- The lamp lights.\n- The switch dims it.\n")).isEqualTo(NumberedCriteria.NONE);
    }

    @Test
    void takesAListThatMixesBulletsAndNumbersOrSkipsANumberAsNotNumbered() {
        assertThat(NumberedCriteria.in("1. The lamp lights.\n- The switch dims it.\n")).isEqualTo(NumberedCriteria.NONE);
        assertThat(NumberedCriteria.in("1. The lamp lights.\n3. The switch dims it.\n")).isEqualTo(NumberedCriteria.NONE);
        assertThat(NumberedCriteria.in("The lamp lights.\n")).isEqualTo(NumberedCriteria.NONE);
    }

    @Test
    void leavesNumberedLinesInsideACodeFenceOut() {
        assertThat(NumberedCriteria.in("1. The command prints:\n\n```\n1. brass\n```\n\n2. The lamp lights.\n").wordings())
                .containsExactly("The command prints:", "The lamp lights.");
    }
}
