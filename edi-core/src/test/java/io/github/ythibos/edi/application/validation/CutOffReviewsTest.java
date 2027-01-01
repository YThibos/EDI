package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.CutOff;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.LimitStop;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class CutOffReviewsTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final String NO_FINDINGS = "{\"findings\": []}";
    private static final Duration TOO_LONG = Duration.ofMinutes(21);

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        home.buildingWith(new RecordingProjectBuild(home.clock()));
        WorkerFixtures.harnessWith(home).queueingValidationsByHand();
    }

    @AfterEach
    void stopTheQueue() {
        home.validationQueue().close();
    }

    @Test
    void startsAReviewARestartOfTheCoreCutOffAgainAtTheSameHeadWithoutAWake() throws IOException {
        Reviewer before = reviewerOf(validated());

        restartTheCore();
        home.superviseReviewers().supervise();
        Reviewer after = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(home.runtime().isRunning(before.window())).isFalse();
        assertThat(home.reviewers().everyAttemptOf(before.validation(), ReviewerKind.READER)).hasSize(2).first()
                .satisfies(cutOff -> assertThat(cutOff.cutOff()).isEqualTo(CutOff.byARestartOfTheCore(ReviewerKind.READER)))
                .satisfies(cutOff -> assertThat(cutOff.isReviewing()).isFalse());
        assertThat(after.validation()).isEqualTo(before.validation());
        assertThat(after.attempt()).isEqualTo(2);
        assertThat(after.session()).isNotEqualTo(before.session());
        assertThat(FixtureRepository.at(home.runtime().lastLaunch().worktree()).head()).isEqualTo(home.validations().get(after.validation()).head());
        assertThat(cutOffWakes()).isEmpty();
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("ReviewerLaunched", "ReviewCutOff", "ReviewerLaunched");
    }

    @Test
    void leavesAReviewerThisCoreLaunchedAlone() throws IOException {
        Reviewer reviewer = reviewerOf(validated());

        home.superviseReviewers().supervise();

        assertThat(latestReaderOf(reviewer)).isEqualTo(reviewer);
        assertThat(home.runtime().isRunning(reviewer.window())).isTrue();
    }

    @Test
    void takesOverAReviewerThatStandsOnAUsageLimitAcrossARestart() throws IOException {
        Reviewer reviewer = reviewerOf(validated());
        UsageLimit limit = new UsageLimit("session limit", home.clock().now().plus(Duration.ofHours(2)));
        home.runtime().transcriptEndsOn(new LimitStop(home.clock().now(), limit));

        restartTheCore();
        home.superviseReviewers().supervise();
        restartTheCore();
        home.superviseReviewers().supervise();

        assertThat(latestReaderOf(reviewer).isReviewing()).isTrue();
        assertThat(latestReaderOf(reviewer).limitPark().limit()).isEqualTo(limit);
        assertThat(home.runtime().isRunning(reviewer.window())).isTrue();
    }

    @Test
    void cutsOffAReviewerThatFallsSilentStartsItAgainOnceAndWakesThePrimary() throws IOException {
        Reviewer silent = reviewerOf(validated());

        home.clock().advance(Duration.ofMinutes(20));
        home.superviseReviewers().supervise();
        boolean reviewingAtTheSetTime = latestReaderOf(silent).isReviewing();
        home.clock().advance(Duration.ofMinutes(1));
        home.superviseReviewers().supervise();
        Validation validation = home.validations().get(silent.validation());
        Reviewer again = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(reviewingAtTheSetTime).isTrue();
        assertThat(home.runtime().isRunning(silent.window())).isFalse();
        assertThat(validation.review().state()).isEqualTo(StageState.RUNNING);
        assertThat(home.reviewers().everyAttemptOf(silent.validation(), ReviewerKind.READER)).first()
                .satisfies(cutOff -> assertThat(cutOff.cutOff().reason()).isEqualTo("the reviewer wrote nothing for 21 minutes"));
        assertThat(again.validation()).isEqualTo(silent.validation());
        assertThat(again.attempt()).isEqualTo(2);
        assertThat(cutOffWakes()).containsExactly(WakeKind.REVIEW_CUT_OFF);
        assertThat(home.inbox().allOf(LAMP)).isEmpty();
    }

    @Test
    void failsAReviewCutOffBySilenceTwiceAndTellsTheWorkerItMayValidateTheSameHeadAgain() throws IOException {
        Validation validation = validated();
        fallsSilent(reviewerOf(validation));
        fallsSilent(home.reviewerLaunches().launchTheNextInTurn().orElseThrow());

        Validation failed = home.validations().get(validation.id());
        assertThat(failed.review().state()).isEqualTo(StageState.FAILED);
        assertThat(failed.review().findings()).extracting(Finding::description).singleElement().asString()
                .contains("the reviewer wrote nothing for 21 minutes, as an earlier one had");
        assertThat(home.inbox().allOf(LAMP)).singleElement().satisfies(message -> assertThat(message.body())
                .contains("was cut off twice: the reviewer wrote nothing for 21 minutes.", "you may run edi validate again at the same head"));
        assertThat(cutOffWakes()).containsExactly(WakeKind.REVIEW_CUT_OFF, WakeKind.REVIEW_CUT_OFF_TWICE);
        assertThat(home.reviewerLaunches().launchTheNextInTurn()).isEmpty();

        Validation again = home.startValidation().validateTheCopyOf(LAMP, Actor.CORE);

        assertThat(again.id()).isNotEqualTo(validation.id());
        assertThat(again.head()).isEqualTo(validation.head());
    }

    @Test
    void recordsTheValidationAsFailedOnceItsReviewWasCutOffTwiceAndItsChecksEnded() throws IOException {
        Validation validation = validated();
        home.verifyTheQueuedValidations();
        fallsSilent(reviewerOf(validation));
        fallsSilent(home.reviewerLaunches().launchTheNextInTurn().orElseThrow());

        assertThat(home.validations().get(validation.id()).outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(home.inbox().allOf(LAMP)).hasSize(1);
    }

    @Test
    void countsNoRestartOfTheCoreTowardsTheSecondSilence() throws IOException {
        reviewerOf(validated());
        restartTheCore();
        home.superviseReviewers().supervise();
        Reviewer afterTheRestart = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        fallsSilent(afterTheRestart);
        Reviewer third = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(third.attempt()).isEqualTo(3);
        assertThat(home.validations().get(third.validation()).review().state()).isEqualTo(StageState.RUNNING);
    }

    @Test
    void neverEndsAReviewerThatStillWritesHoweverLongItReviews() throws IOException {
        Reviewer slow = reviewerOf(validated());

        for (int quarter = 0; quarter < 12; quarter++) {
            home.clock().advance(Duration.ofMinutes(15));
            home.runtime().transcriptLastWrittenAt(home.clock().now());
            home.clock().advance(Duration.ofMinutes(5));
            home.superviseReviewers().supervise();
        }

        assertThat(latestReaderOf(slow).isReviewing()).isTrue();
        assertThat(home.runtime().isRunning(slow.window())).isTrue();
    }

    @Test
    void endsASilentReviewerAfterTheTimeTheMachineProfileSets() throws IOException {
        Path profile = home.home().machineProfile();
        Files.writeString(profile, Files.readString(profile) + "supervision:\n  reviewerSilentAfter: PT5M\n");
        Reviewer reviewer = reviewerOf(validated());

        home.clock().advance(Duration.ofMinutes(6));
        home.superviseReviewers().supervise();

        assertThat(latestReaderOf(reviewer).fellSilent()).isTrue();
    }

    @Test
    void keepsAReportThatLandedBeforeTheReviewerWasCutOff() throws IOException {
        Reviewer reviewer = reviewerOf(validated());
        home.reportReview().report(reviewer.validation(), NO_FINDINGS);

        home.endReview().cutOff(reviewer, CutOff.bySilence(ReviewerKind.READER, TOO_LONG));

        assertThat(latestReaderOf(reviewer).reported()).isTrue();
        assertThat(latestReaderOf(reviewer).wasCutOff()).isFalse();
        assertThat(cutOffWakes()).isEmpty();
    }

    @Test
    void startsAnEndToEndSessionThatFellSilentAgainInAFreshWorktreeAtTheSameHead() throws IOException {
        WorkerFixtures.harnessWith(home, "endToEnd: true", "quickChecks: ./quick-checks.sh").queueingValidationsByHand();
        Validation validation = validated();
        home.verifyTheQueuedValidations();
        home.reportReview().report(reviewerOf(validation).validation(), NO_FINDINGS);
        Reviewer session = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        Path leftBehind = Files.writeString(home.runtime().lastLaunch().worktree().resolve("lamp.txt"), "left half fitted\n");

        fallsSilent(session);
        Reviewer again = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(List.of(session, again)).extracting(Reviewer::kind).containsOnly(ReviewerKind.END_TO_END);
        assertThat(again.attempt()).isEqualTo(2);
        assertThat(leftBehind).hasContent("brass");
        assertThat(FixtureRepository.at(home.runtime().lastLaunch().worktree()).head()).isEqualTo(validation.head());
    }

    private Validation validated() throws IOException {
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        FixtureRepository.at(home.workersRoot().copyOf(HARNESS, LAMP)).write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
        return home.startValidation().validateTheCopyOf(LAMP, Actor.CORE);
    }

    private Reviewer reviewerOf(Validation validation) {
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        assertThat(reviewer.validation()).isEqualTo(validation.id());
        return reviewer;
    }

    private void fallsSilent(Reviewer reviewer) {
        home.clock().advance(TOO_LONG);
        home.superviseReviewers().supervise();
        assertThat(home.reviewers().latestOf(reviewer.validation(), reviewer.kind()).orElseThrow().fellSilent()).isTrue();
    }

    private void restartTheCore() throws IOException {
        home.validationQueue().close();
        home.clock().advance(Duration.ofSeconds(30));
        home = home.restarted().queueingValidationsByHand();
    }

    private Reviewer latestReaderOf(Reviewer reviewer) {
        return home.reviewers().latestOf(reviewer.validation(), ReviewerKind.READER).orElseThrow();
    }

    private List<WakeKind> cutOffWakes() {
        return home.wakes().unacknowledged().stream().map(queued -> queued.wake().kind())
                .filter(List.of(WakeKind.REVIEW_CUT_OFF, WakeKind.REVIEW_CUT_OFF_TWICE)::contains).toList();
    }
}
