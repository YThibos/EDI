package io.github.ythibos.edi.web.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.validation.TaskValidations;
import io.github.ythibos.edi.application.validation.TaskValidations.Reading;
import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.FindingSeverity;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.ReviewRules;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ShadowValidation;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.validation.VerifyCheck;
import io.github.ythibos.edi.domain.validation.VerifyCommand;
import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.WorkerWindow;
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
        Validation failed = validation(1, "2222", ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK), false)
                .withEvidence(QUICK_CHECKS.startedAt(STARTED).exitedWith(1, STARTED.plusSeconds(192)))
                .withEvidence(PUBLISH_CHECK.startedAt(STARTED.plusSeconds(192)).exitedWith(0, STARTED.plusSeconds(194)))
                .finished()).afterAStageFinished();
        Validation running = validation(2, "3333", ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK), false)
                .withEvidence(QUICK_CHECKS.startedAt(STARTED.plusSeconds(300))));

        assertThat(text.text(new TaskValidations(LAMP, List.of(), List.of(Reading.unreviewed(failed), Reading.unreviewed(running))))).isEqualTo("""
                fit-lamp: 2 validations

                Validation 1 at 2222: failed
                  Against main from 1111, started 2026-12-02 09:00 UTC
                  Verify: failed
                    the quick checks   ./mvnw -B -ntp test -Pfast            exit 1   3m 12s  /logs/1/quick-checks.log
                    the publish check  edi publish-check --range 1111..2222  exit 0   2s      /logs/1/publish-check.log
                    1. error, fix: the quick checks exited 1; its output is in /logs/1/quick-checks.log

                Validation 2 at 3333: running
                  Against main from 1111, started 2026-12-02 09:00 UTC
                  Verify: running
                    the quick checks   ./mvnw -B -ntp test -Pfast            running          /logs/1/quick-checks.log
                    the publish check  edi publish-check --range 1111..2222  not run          /logs/1/publish-check.log
                """);
    }

    @Test
    void printsTheStageAndTheCommandASupersededValidationLeftUnfinishedAsNotFinished() {
        Validation superseded = validation(1, "2222", ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK), false)
                .withEvidence(QUICK_CHECKS.startedAt(STARTED))).superseded();

        assertThat(text.text(new TaskValidations(LAMP, List.of(), List.of(Reading.unreviewed(superseded))))).isEqualTo("""
                fit-lamp: 1 validation

                Validation 1 at 2222: superseded
                  Against main from 1111, started 2026-12-02 09:00 UTC
                  Verify: did not finish
                    the quick checks   ./mvnw -B -ntp test -Pfast            did not finish    /logs/1/quick-checks.log
                    the publish check  edi publish-check --range 1111..2222  not run           /logs/1/publish-check.log
                """);
    }

    @Test
    void printsTheReviewerAndTheEndToEndSessionOfEachValidation() {
        Validation reviewed = validation(1, "2222", ValidationStage.verifying(List.of(), false).finished());
        reviewed = reviewed.startingItsStage(ValidationStage.reviewing()).withStage(ValidationStage.reviewing().reviewed(List.of(
                Finding.raised(FindingSeverity.ERROR, "src/Lamp.java", 12, "An explanatory comment.", FindingAction.FIX)))).afterAStageFinished();
        Reviewer reported = Reviewer.launched(reviewed, ReviewerKind.READER, UUID.randomUUID(), LoginName.DEFAULT, new WorkerWindow("edi", 1, STARTED, "@1", 2), STARTED,
                new BootId("boot"), new ReviewRules("abc123", List.of())).reported(new TokenUsage(100, 2000, 300, 40), STARTED.plusSeconds(600));
        Validation running = validation(2, "3333", ValidationStage.verifying(List.of(), false)).startingItsStage(ValidationStage.reviewing());
        Reviewer endToEnd = Reviewer.launched(running, ReviewerKind.END_TO_END, UUID.randomUUID(), LoginName.DEFAULT,
                new WorkerWindow("edi", 1, STARTED, "@3", 4), STARTED, new BootId("boot"), ReviewRules.NONE);
        Reviewer parked = Reviewer.launched(running, ReviewerKind.READER, UUID.randomUUID(), LoginName.DEFAULT, new WorkerWindow("edi", 1, STARTED, "@2", 3), STARTED,
                new BootId("boot"), ReviewRules.NONE).parkedOn(new UsageLimit("session limit", STARTED.plusSeconds(3600)), STARTED.plusSeconds(60));

        String printed = text.text(new TaskValidations(LAMP, List.of(), List.of(
                reading(reviewed, Optional.of(reported), Optional.empty(), Optional.empty()),
                reading(running, Optional.of(parked), Optional.of(endToEnd), Optional.empty()))));

        assertThat(printed).contains("""
                  Review: failed
                    1. error, fix: src/Lamp.java:12 An explanatory comment.
                  Reviewer, round 1: reported, 2440 tokens, against the review rules at abc123
                """);
        assertThat(printed).contains("  Reviewer, round 1: reviewing, against the review rules at no commit, parked on its session limit until"
                + " 2026-12-02 10:00 UTC\n  End-to-end session, round 1: running\n");
    }

    @Test
    void printsTheReviewRoundAndItsScopeOnlyForAValidationWithAReviewStage() {
        Validation behind = validation(1, "2222", ValidationStage.behindTheTarget("origin/main", "4444")).afterAStageFinished();
        Validation reviewing = validation(2, "3333", ValidationStage.reviewing());

        assertThat(text.text(new TaskValidations(LAMP, List.of(), List.of(Reading.unreviewed(behind), Reading.unreviewed(reviewing))))).isEqualTo("""
                fit-lamp: 2 validations

                Validation 1 at 2222: failed
                  Against main from 1111, started 2026-12-02 09:00 UTC
                  BaseSync: failed
                    1. error, fix: origin/main moved to 4444, which the head does not hold: merge it into the branch with a merge commit, \
                never a rebase, and validate again.

                Validation 2 at 3333: running
                  Against main from 1111, started 2026-12-02 09:00 UTC
                  Review round 1, reading the whole change
                  Review: running
                """);
    }

    @Test
    void printsThePublishedHeadAndTheRequestTextEdiComposed() {
        Validation published = validation(1, "2222", ValidationStage.verifying(List.of(), false).finished()).afterAStageFinished()
                .withStage(ValidationStage.publishing().published()).afterAStageFinished();
        Publication publication = Publication.composed(new RequestText("HRN-3 Fit the lamp", "## Verification\n\nVerify ran these checks on 2222:"), Optional.empty())
                .pushedAt("2222");

        String printed = text.text(new TaskValidations(LAMP, List.of(), List.of(reading(published, Optional.empty(), Optional.empty(), Optional.of(publication)))));

        assertThat(printed).endsWith("""
                  Publish: passed
                  Checks: running
                  Published 2222
                  Request text composed: HRN-3 Fit the lamp
                    ## Verification

                    Verify ran these checks on 2222:
                """);
    }

    @Test
    void listsEachShadowValidationInTheStoreBeforeTheValidationsOfRecordWithARunningOneAsAbandoned() {
        Validation ofRecord = validation(3, "4444", ValidationStage.verifying(List.of(), false).finished()).afterAStageFinished();
        List<ShadowValidation> inShadow = List.of(new ShadowValidation(new ValidationId(1), LAMP, "2222", ValidationOutcome.FAILED),
                new ShadowValidation(new ValidationId(2), LAMP, "3333", ValidationOutcome.RUNNING));

        String printed = text.text(new TaskValidations(LAMP, inShadow, List.of(Reading.unreviewed(ofRecord))));

        assertThat(printed).startsWith("""
                fit-lamp: 3 validations

                Validation 1 at 2222, in shadow: failed

                Validation 2 at 3333, in shadow: abandoned

                Validation 3 at 4444: running
                """);
    }

    private static Reading reading(Validation validation, Optional<Reviewer> reviewer, Optional<Reviewer> endToEnd, Optional<Publication> publication) {
        return new Reading(validation, reviewer, endToEnd, publication, List.of(), Optional.empty());
    }

    private static Validation validation(long id, String head, ValidationStage verify) {
        return new Validation(new ValidationId(id), LAMP, head, new BaseBranch("main"), "1111", new PipelineIntent("Fit the lamp."), true,
                Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(verify), ValidationOutcome.RUNNING, STARTED);
    }
}
