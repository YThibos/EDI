package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;

class VerifyPlanTest {

    private static final Validation LAMP = new Validation(new ValidationId(1), new TaskId("fit-lamp"), "2222", new BaseBranch("main"), "1111",
            new PipelineIntent("Fit the lamp."), ValidationRole.SHADOW, true, Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(), ValidationOutcome.RUNNING,
            Instant.parse("2026-12-02T09:00:00Z"));

    @Test
    void runsOnlyTheQuickChecksAndThePublishCheckWhereTheProjectsCiRuns() {
        VerifyPlan plan = new VerifyPlan(true, "./mvnw -B -ntp test -Pfast", "./mvnw -B verify", "./mvnw -B -Pnative,quick-build verify");

        assertThat(plan.commands(LAMP)).containsExactly(
                new VerifyCommand(VerifyCheck.QUICK_CHECKS, "./mvnw -B -ntp test -Pfast"),
                new VerifyCommand(VerifyCheck.PUBLISH_CHECK, "edi publish-check --range 1111..2222"));
    }

    @Test
    void runsOnlyThePublishCheckWhereTheProjectsCiRunsAndItNamesNoQuickChecks() {
        VerifyPlan plan = new VerifyPlan(true, null, "./mvnw -B verify", null);

        assertThat(plan.commands(LAMP)).extracting(VerifyCommand::check).containsExactly(VerifyCheck.PUBLISH_CHECK);
    }

    @Test
    void runsTheFullLocalBuildWhereTheProjectsCiDoesNotRun() {
        VerifyPlan plan = new VerifyPlan(false, "./mvnw -B -ntp test -Pfast", "./mvnw -B verify", "./mvnw -B -Pnative,quick-build verify");

        assertThat(plan.commands(LAMP)).extracting(VerifyCommand::check)
                .containsExactly(VerifyCheck.VERIFY, VerifyCheck.NATIVE_BUILD, VerifyCheck.PUBLISH_CHECK);
    }

    @Test
    void leavesOutTheNativeBuildOfAProjectThatRegistersNone() {
        VerifyPlan plan = new VerifyPlan(false, null, "make check", null);

        assertThat(plan.commands(LAMP)).extracting(VerifyCommand::check).containsExactly(VerifyCheck.VERIFY, VerifyCheck.PUBLISH_CHECK);
    }
}
