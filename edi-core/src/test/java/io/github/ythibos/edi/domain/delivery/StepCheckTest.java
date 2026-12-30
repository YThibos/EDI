package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

class StepCheckTest {

    private static final Instant AT = Instant.parse("2026-12-29T09:00:00Z");

    @Test
    void holdsTheCommandItsAnswerTheVerdictAndTheMoment() {
        assertThat(StepCheck.reported(" edi health ", "running\n", "passed", AT)).isEqualTo(new StepCheck("edi health", "running", CheckVerdict.PASSED, AT));
        assertThat(StepCheck.reported("edi health", "stopped", "failed", AT).passed()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({",running,passed,command you ran", "edi health,' ',passed,answer it gave", "edi health,running,,verdict"})
    void refusesACheckThatLacksOneOfTheThree(String command, String answer, String verdict, String missing) {
        assertThatThrownBy(() -> StepCheck.reported(command, answer, verdict, AT))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.STEP_EVIDENCE))
                .hasMessage("A check of a step names the command you ran, the answer it gave and a verdict, passed or failed; the " + missing + " is missing.");
    }

    @Test
    void refusesAVerdictThatIsNeitherPassedNorFailed() {
        assertThatThrownBy(() -> StepCheck.reported("edi health", "running", "probably", AT)).isInstanceOf(Refusal.class)
                .hasMessage("A check's verdict is passed or failed, not probably.");
    }

    @Test
    void refusesAnAnswerTooLongToReadAsEvidence() {
        assertThat(StepCheck.reported("edi health", "x".repeat(2000), "passed", AT).answer()).hasSize(2000);
        assertThatThrownBy(() -> StepCheck.reported("edi health", "x".repeat(2001), "passed", AT)).isInstanceOf(Refusal.class)
                .hasMessage("The answer is 2,001 characters long; give the lines of it that show the verdict, 2,000 characters at most.");
    }
}
