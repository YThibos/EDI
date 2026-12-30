package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PipelineRunTest {

    @ParameterizedTest
    @CsvSource({
            "running, review, false, true",
            "awaiting_approval, review, false, true",
            "running, , false, true",
            "running, ci, false, true",
            "running, ci, true, false",
            "completed, , false, false",
            "failed, test, false, false",
            "cancelled, review, false, false",
            "checks_passed, ci, true, false" })
    void isUnderWayUntilItEndsUnlessItOnlyWatchesChecksThatPassed(String status, String step, boolean checksPassed, boolean underWay) {
        PipelineRun run = new PipelineRun("01RUN", status, step, false, "1111", null, checksPassed);

        assertThat(run.isUnderWay()).isEqualTo(underWay);
    }
}
