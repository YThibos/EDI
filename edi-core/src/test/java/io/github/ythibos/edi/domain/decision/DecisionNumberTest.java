package io.github.ythibos.edi.domain.decision;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DecisionNumberTest {

    @Test
    void findsEveryDecisionNumberWrittenAsAWordInText() {
        String text = "D12 takes over option A of (D8); D12 again, then D3.";

        assertThat(DecisionNumber.namedIn(text)).extracting(DecisionNumber::toString).containsExactly("D12", "D8", "D3");
    }

    @Test
    void takesNoPartOfAnotherWordOrANumberNoDecisionCanHaveForADecisionNumber() {
        String text = "SD1, D7b, D0, D1234567890 and the D-ring";

        assertThat(DecisionNumber.namedIn(text)).isEmpty();
    }
}
