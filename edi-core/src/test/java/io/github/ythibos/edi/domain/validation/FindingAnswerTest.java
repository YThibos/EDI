package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

class FindingAnswerTest {

    @Test
    void refusesAReasonOnAFixAsAnAnswerTheWorkerCanCorrect() {
        assertThatThrownBy(() -> new FindingAnswer(FindingAnswer.Kind.FIXED, "Turned it the right way up."))
                .isInstanceOf(Refusal.class)
                .hasMessage("A fix carries no reason, the commit on top is its answer: give --why only with --dismiss.")
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.VALIDATION_ANSWER);
    }

    @Test
    void takesABlankReasonOnAFixAsNoReason() {
        assertThat(new FindingAnswer(FindingAnswer.Kind.FIXED, " ")).isEqualTo(FindingAnswer.fixed());
    }
}
