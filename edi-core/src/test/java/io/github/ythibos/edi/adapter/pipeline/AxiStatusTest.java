package io.github.ythibos.edi.adapter.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.validation.PipelineRun;


class AxiStatusTest {

    @Test
    void readsTheRunningRunOfTheCurrentBranchWithItsActiveStep() throws IOException {
        assertThat(AxiStatus.currentRunIn(fixture("status-with-a-running-run.toon"), "feature/HRN-3")).contains(new PipelineRun(
                "01M527P0FFESZMZCVXFT9VHVW5", "running", "ci", false, "aacda7bfd12398c1d7960f58d68177e003550ad7",
                "https://github.com/example-owner/harness/pull/6", false));
    }

    @Test
    void readsARunThatFailedInAStepOfItsOwnWithThatStep() throws IOException {
        PipelineRun failed = AxiStatus.currentRunIn(fixture("status-with-a-run-that-failed-its-tests.toon"), "feature/HRN-3").orElseThrow();

        assertThat(failed.status()).isEqualTo("failed");
        assertThat(failed.isRunning()).isFalse();
        assertThat(failed.step()).isEqualTo("test");
        assertThat(failed.stoppedByThePipelineService()).isFalse();
    }

    @Test
    void readsARunTheShutdownOfThePipelinesServiceStoppedWithTheStepItStoppedInAndWithoutAMergeRequest() throws IOException {
        PipelineRun stopped = AxiStatus.currentRunIn(fixture("status-with-a-failed-run.toon"), "feature/HRN-3").orElseThrow();

        assertThat(stopped.status()).isEqualTo("failed");
        assertThat(stopped.step()).isEqualTo("review");
        assertThat(stopped.stoppedByThePipelineService()).isTrue();
        assertThat(stopped.mergeRequestUrl()).isNull();
    }

    @Test
    void readsARunThatSkippedItsCiStepAsPassedWithNoStepLeft() throws IOException {
        PipelineRun passed = AxiStatus.currentRunIn(fixture("status-with-a-run-that-skipped-ci.toon"), "feature/HRN-3").orElseThrow();

        assertThat(passed.status()).isEqualTo("completed");
        assertThat(passed.isRunning()).isFalse();
        assertThat(passed.step()).isNull();
        assertThat(passed.stoppedByThePipelineService()).isFalse();
    }

    @Test
    void readsTheRunItAskedForWhenThePipelineLabelsItAnotherBranchs() throws IOException {
        String asked = fixture("status-with-a-running-run.toon");

        assertThat(AxiStatus.currentRunIn("current_branch: main\n" + asked.replaceFirst("(?m)^run:$", "other_branch_run:"), "feature/HRN-3"))
                .isPresent().isEqualTo(AxiStatus.currentRunIn(asked, "feature/HRN-3"));
    }

    @Test
    void findsNoRunWhenTheBranchHasNoneOrTheBlockIsAnotherBranchs() throws IOException {
        assertThat(AxiStatus.currentRunIn(fixture("status-without-a-run.toon"), "feature/HRN-3")).isEmpty();
        assertThat(AxiStatus.currentRunIn(fixture("status-with-a-running-run.toon"), "feature/HRN-4")).isEmpty();
        assertThat(AxiStatus.currentRunIn("", "feature/HRN-3")).isEmpty();
    }

    private static String fixture(String name) throws IOException {
        return PipelineStatusFixtures.statusIn(name);
    }
}
