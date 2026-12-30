package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;

class ValidationTest {

    private static final Instant START = Instant.parse("2026-12-02T09:00:00Z");
    private static final CommandEvidence QUICK_CHECKS =
            CommandEvidence.planned(new VerifyCommand(VerifyCheck.QUICK_CHECKS, "./mvnw -B -ntp test -Pfast"), "/logs/quick-checks.log");
    private static final CommandEvidence PUBLISH_CHECK =
            CommandEvidence.planned(new VerifyCommand(VerifyCheck.PUBLISH_CHECK, "edi publish-check --range 1111..2222"), "/logs/publish-check.log");

    @Test
    void runsOnlyTheCommandsWhoseExitIsNotRecorded() {
        ValidationStage verify = ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK), false)
                .withEvidence(QUICK_CHECKS.startedAt(START).exitedWith(0, START.plusSeconds(200)))
                .withEvidence(PUBLISH_CHECK.startedAt(START.plusSeconds(200)));

        assertThat(verify.commandsToRun()).extracting(command -> command.command().check()).containsExactly(VerifyCheck.PUBLISH_CHECK);
        assertThat(verify.evidence().getFirst().duration()).isEqualTo(Duration.ofSeconds(200));
    }

    @Test
    void startsItsPublishStageOnceEveryCommandExitedCleanlyThenReadsItsChecksAndPassesOnceTheRequestIsReadyForReview() {
        Validation validation = validationWith(ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK), false)
                .withEvidence(QUICK_CHECKS.startedAt(START).exitedWith(0, START.plusSeconds(200)))
                .withEvidence(PUBLISH_CHECK.startedAt(START).exitedWith(0, START.plusSeconds(1))));

        Validation verified = validation.withStage(validation.verify().finished()).afterAStageFinished();
        Validation published = verified.withStage(verified.publish().published()).afterAStageFinished();
        Validation ready = published.withStage(published.checks().readyForReview()).afterAStageFinished();

        assertThat(verified.verify().state()).isEqualTo(StageState.PASSED);
        assertThat(verified.verify().findings()).isEmpty();
        assertThat(verified.outcome()).isEqualTo(ValidationOutcome.RUNNING);
        assertThat(verified.isPublishing()).isTrue();
        assertThat(published.stages()).extracting(ValidationStage::name).containsExactly(StageName.VERIFY, StageName.PUBLISH, StageName.CHECKS);
        assertThat(published.isPublishing()).isFalse();
        assertThat(published.isReadingItsChecks()).isTrue();
        assertThat(published.readsItsPinnedHead()).isFalse();
        assertThat(published.outcome()).isEqualTo(ValidationOutcome.RUNNING);
        assertThat(ready.isReadingItsChecks()).isFalse();
        assertThat(ready.outcome()).isEqualTo(ValidationOutcome.PASSED);
    }

    @Test
    void failsOnAFailingCheckOrAConflictWithAFixFindingThatTheNextHeadAnswersRatherThanTheWorker() {
        MergeRequestAddress request = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);
        Validation validation = validationWith(ValidationStage.verifying(List.of(PUBLISH_CHECK), false)
                .withEvidence(PUBLISH_CHECK.startedAt(START).exitedWith(0, START.plusSeconds(1))));
        Validation verified = validation.withStage(validation.verify().finished()).afterAStageFinished();
        Validation published = verified.withStage(verified.publish().published()).afterAStageFinished();

        Validation failing = published.withStage(published.checks().failedOnTheRequest(Finding.ofFailingChecks(request, "2222"))).afterAStageFinished();
        Validation conflicting = published.withStage(published.checks()
                .failedOnTheRequest(Finding.ofAConflictWithTheTarget(request, "origin/main", "3333"))).afterAStageFinished();

        assertThat(failing.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(failing.checks().findings()).singleElement().satisfies(finding -> {
            assertThat(finding.description()).isEqualTo("The checks of https://github.com/example-owner/harness/pull/7 fail at 2222: read them on the"
                    + " forge, fix them with a commit on top, never by rewriting history, and validate again.");
            assertThat(finding.action()).isEqualTo(FindingAction.FIX);
        });
        assertThat(conflicting.checks().findings()).singleElement().satisfies(finding -> assertThat(finding.description()).isEqualTo(
                "https://github.com/example-owner/harness/pull/7 conflicts with origin/main at 3333: merge it into the branch with a merge commit,"
                        + " never a rebase, and validate again."));
        assertThat(failing.findingsAwaitingTheirFix()).isEmpty();
        assertThatThrownBy(() -> failing.answered(StageName.CHECKS, List.of(1), FindingAnswer.fixed())).isInstanceOf(Refusal.class)
                .hasMessageStartingWith("Checks is answered by a head whose request passes them");
    }

    @Test
    void passesWithoutAPublishStageOnceEveryCommandExitedCleanlyWhenItPublishesNothing() {
        Validation validation = validationWith(ValidationStage.verifying(List.of(PUBLISH_CHECK), false)
                .withEvidence(PUBLISH_CHECK.startedAt(START).exitedWith(0, START.plusSeconds(1))), false);

        Validation verified = validation.withStage(validation.verify().finished()).afterAStageFinished();

        assertThat(verified.stages()).extracting(ValidationStage::name).containsExactly(StageName.VERIFY);
        assertThat(verified.outcome()).isEqualTo(ValidationOutcome.PASSED);
    }

    @Test
    void failsWithANoteNamingTheCauseWhenItsPublicationIsRefused() {
        Validation validation = validationWith(ValidationStage.verifying(List.of(PUBLISH_CHECK), false)
                .withEvidence(PUBLISH_CHECK.startedAt(START).exitedWith(0, START.plusSeconds(1))));
        Validation verified = validation.withStage(validation.verify().finished()).afterAStageFinished();

        Validation refused = verified.withStage(verified.publish().refused("line 3 of the description is an attribution line.")).afterAStageFinished();

        assertThat(refused.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(refused.publish().findings()).singleElement().satisfies(finding -> {
            assertThat(finding.description()).isEqualTo("Publish was refused: line 3 of the description is an attribution line.");
            assertThat(finding.action()).isEqualTo(FindingAction.NOTE);
        });
        assertThat(refused.findingsAwaitingTheirFix()).isEmpty();
    }

    @Test
    void refusesAnAnswerToARefusedPublicationNamingWhatClearsIt() {
        Validation validation = validationWith(ValidationStage.verifying(List.of(PUBLISH_CHECK), false)
                .withEvidence(PUBLISH_CHECK.startedAt(START).exitedWith(0, START.plusSeconds(1))));
        Validation verified = validation.withStage(validation.verify().finished()).afterAStageFinished();
        Validation refused = verified.withStage(verified.publish().refused("line 3 of the description is an attribution line.")).afterAStageFinished();

        assertThatThrownBy(() -> refused.answered(StageName.PUBLISH, List.of(1), FindingAnswer.dismissed("The note was mine.")))
                .isInstanceOf(Refusal.class)
                .hasMessage("Publish takes no answer: its finding names a cause outside the head, so fix that cause and validate again.");
    }

    @Test
    void failsWithAFindingForTheWorkerToFixForEachCommandThatFailedOrDidNotFinish() {
        Validation validation = validationWith(ValidationStage.verifying(List.of(QUICK_CHECKS, PUBLISH_CHECK), false)
                .withEvidence(QUICK_CHECKS.startedAt(START).exitedWith(1, START.plusSeconds(200)))
                .withEvidence(PUBLISH_CHECK.startedAt(START)));

        Validation concluded = validation.withStage(validation.verify().finished()).afterAStageFinished();

        assertThat(concluded.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(concluded.verify().findings()).extracting(Finding::description).containsExactly(
                "the quick checks exited 1; its output is in /logs/quick-checks.log",
                "the publish check did not finish; its output is in /logs/publish-check.log");
        assertThat(concluded.verify().findings()).extracting(Finding::action).containsOnly(FindingAction.FIX);
        assertThat(concluded.stage(StageName.PUBLISH)).isEmpty();
    }

    @Test
    void namesEveryCommitAHeadWouldDropFromTheOneValidatedBeforeIt() {
        Validation previous = validationWith(ValidationStage.verifying(List.of(), false));
        DroppedCommits dropped = new DroppedCommits(previous, "3333333333333333", List.of(
                new BranchCommit("4444444444444444", "HRN-3 Fit the lamp", false), new BranchCommit("5555555555555555", "HRN-3 Polish the brass", false)));

        assertThat(dropped.isAny()).isTrue();
        assertThat(dropped.reason()).isEqualTo("The validation of 333333333333 is refused: it does not descend from 2222, which validation 7 validated,"
                + " and would drop 444444444444 \"HRN-3 Fit the lamp\", 555555555555 \"HRN-3 Polish the brass\".");
    }

    @Test
    void keepsAFindingsLineOnlyOnItsFile() {
        assertThat(Finding.raised(FindingSeverity.WARNING, "src/Lamp.java", 12, "A long method.", FindingAction.NOTE).place()).contains("src/Lamp.java:12");
        assertThatIllegalArgumentException().isThrownBy(() -> Finding.raised(FindingSeverity.WARNING, null, 12, "A long method.", FindingAction.NOTE));
    }

    @Test
    void holdsTheRequestBackAsTheRunOfRecordUntilItPassedAtTheRequestsHead() {
        Validation running = validationWith(ValidationStage.verifying(List.of(), false), false);
        Validation failed = running.withStage(running.verify().couldNotRun("the core stopped")).afterAStageFinished();
        Validation passed = running.withStage(running.verify().finished()).afterAStageFinished();

        assertThat(running.whatStillChanges(requestAt("2222"))).isEqualTo("its validation is still at work in its Verify stage");
        assertThat(failed.stillChanges(requestAt("2222"))).isTrue();
        assertThat(failed.whatStillChanges(requestAt("2222"))).isEqualTo("its validation failed in its Verify stage");
        assertThat(passed.stillChanges(requestAt("2222"))).isFalse();
        assertThat(passed.stillChanges(requestAt("3333"))).isTrue();
        assertThat(passed.whatStillChanges(requestAt("3333"))).isEqualTo("its validation passed at 2222, not at its request's head");
    }

    @Test
    void letsTheReadyGuardThroughOnlyWithItsPassAtTheDeliveredHead() {
        Validation running = validationWith(ValidationStage.verifying(List.of(), false), false);
        Validation passed = running.withStage(running.verify().finished()).afterAStageFinished();

        assertThat(requestAt("2222").asTheForgeShowsIt(running.whatHoldsTheReview(requestAt("2222")), Optional.empty()).heldByItsRun())
                .contains("its validation is still at work in its Verify stage");
        assertThat(requestAt("2222").asTheForgeShowsIt(passed.whatHoldsTheReview(requestAt("2222")), Optional.empty()).heldByItsRun()).isEmpty();
        assertThat(requestAt("3333").asTheForgeShowsIt(passed.whatHoldsTheReview(requestAt("3333")), Optional.empty()).heldByItsRun())
                .contains("its validation passed at 2222, not at its request's head");
    }

    @Test
    void givesEachProjectSettingItsRole() {
        assertThat(ValidationSetting.named("no-mistakes").roleOfEdisValidations()).isEmpty();
        assertThat(ValidationSetting.named("shadow").roleOfEdisValidations()).contains(ValidationRole.SHADOW);
        assertThat(ValidationSetting.named("edi").roleOfEdisValidations()).contains(ValidationRole.RECORD);
    }

    private static Delivery requestAt(String head) {
        MergeRequestAddress address = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);
        MergeRequestView view = new MergeRequestView(address, MergeRequestState.OPEN, false, "feature/HRN-3", "main", head, HeadChecks.PASSED,
                Mergeability.MERGEABLE, null, null);
        return Delivery.of(new TaskId("fit-lamp"), view, new BaseBranch("main"), START);
    }

    @ParameterizedTest
    @CsvSource({ "RUNNING, true", "AWAITING_THE_WORKER, true", "AWAITING_THE_CAPTAIN, true", "PASSED, false", "FAILED, false", "SUPERSEDED, false" })
    void isUnderWayUntilItPassesFailsOrIsSuperseded(ValidationOutcome outcome, boolean underWay) {
        assertThat(validationIn(outcome).isUnderWay()).isEqualTo(underWay);
    }

    @Test
    void noValidationYetIsNeverUnderWay() {
        assertThat(new NoValidationYet(new TaskId("fit-lamp")).isUnderWay()).isFalse();
    }

    private static Validation validationWith(ValidationStage verify) {
        return validationWith(verify, true);
    }

    private static Validation validationWith(ValidationStage verify, boolean publishes) {
        return new Validation(new ValidationId(7), new TaskId("fit-lamp"), "2222", new BaseBranch("main"), "1111", new PipelineIntent("Fit the lamp."),
                ValidationRole.SHADOW, publishes, Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(verify), ValidationOutcome.RUNNING, START);
    }

    private static Validation validationIn(ValidationOutcome outcome) {
        return new Validation(new ValidationId(7), new TaskId("fit-lamp"), "2222", new BaseBranch("main"), "1111", new PipelineIntent("Fit the lamp."),
                ValidationRole.RECORD, true, Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, List.of(ValidationStage.verifying(List.of(), false)), outcome,
                START);
    }
}
