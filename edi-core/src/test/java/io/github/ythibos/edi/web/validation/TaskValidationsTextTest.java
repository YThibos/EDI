package io.github.ythibos.edi.web.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.validation.TaskValidations;
import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ValidationRole;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.validation.VerifyCheck;
import io.github.ythibos.edi.domain.validation.VerifyCommand;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.web.text.Moments;

class TaskValidationsTextTest {

    private static final Instant STARTED = Instant.parse("2026-12-02T09:00:00Z");
    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final CommandEvidence QUICK_CHECKS =
            CommandEvidence.planned(new VerifyCommand(VerifyCheck.QUICK_CHECKS, "./mvnw -B -ntp test -Pfast"), "/logs/1/quick-checks.log");
    private static final CommandEvidence PUBLISH_CHECK =
            CommandEvidence.planned(new VerifyCommand(VerifyCheck.PUBLISH_CHECK, "edi publish-check --range 1111..2222"), "/logs/1/publish-check.log");

    private final TaskValidationsText text = new TaskValidationsText(new Moments(new ManualClock(STARTED)));

    @Test
    void printsEachValidationWithItsStagesTheirStateAndTheirEvidence() {
        Validation failed = validation(1, "2222", ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK))
                .withEvidence(QUICK_CHECKS.startedAt(STARTED).exitedWith(1, STARTED.plusSeconds(192)))
                .withEvidence(PUBLISH_CHECK.startedAt(STARTED.plusSeconds(192)).exitedWith(0, STARTED.plusSeconds(194)))
                .finished()).concluded();
        Validation running = validation(2, "3333", ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK))
                .withEvidence(QUICK_CHECKS.startedAt(STARTED.plusSeconds(300))));

        assertThat(text.text(new TaskValidations(LAMP, List.of(failed, running)))).isEqualTo("""
                fit-lamp: 2 validations

                Validation 1 at 2222, in shadow: failed
                  Against main from 1111, started 2026-12-02 09:00 UTC
                  Verify: failed
                    the quick checks   ./mvnw -B -ntp test -Pfast            exit 1   3m 12s  /logs/1/quick-checks.log
                    the publish check  edi publish-check --range 1111..2222  exit 0   2s      /logs/1/publish-check.log
                    error, fix: the quick checks exited 1; its output is in /logs/1/quick-checks.log

                Validation 2 at 3333, in shadow: running
                  Against main from 1111, started 2026-12-02 09:00 UTC
                  Verify: running
                    the quick checks   ./mvnw -B -ntp test -Pfast            running          /logs/1/quick-checks.log
                    the publish check  edi publish-check --range 1111..2222  not run          /logs/1/publish-check.log
                """);
    }

    @Test
    void printsTheStageAndTheCommandASupersededValidationLeftUnfinishedAsNotFinished() {
        Validation superseded = validation(1, "2222", ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK))
                .withEvidence(QUICK_CHECKS.startedAt(STARTED))).superseded();

        assertThat(text.text(new TaskValidations(LAMP, List.of(superseded)))).isEqualTo("""
                fit-lamp: 1 validation

                Validation 1 at 2222, in shadow: superseded
                  Against main from 1111, started 2026-12-02 09:00 UTC
                  Verify: did not finish
                    the quick checks   ./mvnw -B -ntp test -Pfast            did not finish    /logs/1/quick-checks.log
                    the publish check  edi publish-check --range 1111..2222  not run           /logs/1/publish-check.log
                """);
    }

    private static Validation validation(long id, String head, ValidationStage verify) {
        return new Validation(new ValidationId(id), LAMP, head, new BaseBranch("main"), "1111", new PipelineIntent("Fit the lamp."), ValidationRole.SHADOW,
                List.of(verify), ValidationOutcome.RUNNING, STARTED);
    }
}
