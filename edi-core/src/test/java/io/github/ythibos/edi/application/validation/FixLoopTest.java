package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.FindingAnswer;
import io.github.ythibos.edi.domain.validation.FindingKey;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.VerifyCheck;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.Handovers;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class FixLoopTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final String QUICK_CHECKS = "./mvnw -B -ntp test -Pfast";
    private static final String UPSIDE_DOWN = """
            {"findings": [{"severity": "error", "file": "lamp.txt", "line": 1, "description": "The lamp is fitted upside down.", "action": "fix"}]}""";
    private static final String NO_FINDINGS = "{\"findings\": []}";

    @TempDir
    private Path directory;

    private TestHome home;
    private Worker worker;

    @BeforeEach
    void dispatchAShipOnAProjectEdiValidates() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        home.buildingWith(new RecordingProjectBuild(home.clock()));
        WorkerFixtures.harnessWith(home, "quickChecks: " + QUICK_CHECKS).queueingValidationsByHand();
        worker = WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
    }

    @AfterEach
    void stopTheQueue() {
        home.validationQueue().close();
    }

    @Test
    void reviewsOnlyTheDeltaOfAFixInTheNextRoundAndGivesTheReviewerTheAnswer() throws IOException {
        String fitted = committed("lamp.txt", "upside down\n", "HRN-3 Fit the lamp");
        Validation first = validatedAndReviewed(UPSIDE_DOWN);
        String turned = committed("lamp.txt", "right way up\n", "HRN-3 Turn the lamp the right way up");

        home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(1), FindingAnswer.fixed(), byTheWorker());
        Validation second = validate();
        String brief = reviewBriefOnceLaunched(second);

        assertThat(first.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(first.head()).isEqualTo(fitted);
        assertThat(second.round()).isEqualTo(2);
        assertThat(second.scope()).isEqualTo(ReviewScope.deltaFrom(fitted));
        assertThat(second.stage(StageName.BASE_SYNC).orElseThrow().state()).isEqualTo(StageState.PASSED);
        assertThat(second.verify().evidence()).extracting(evidence -> evidence.command().check())
                .containsExactly(VerifyCheck.QUICK_CHECKS, VerifyCheck.PUBLISH_CHECK);
        assertThat(brief).contains("round 2", "git diff " + fitted + " " + turned, "- `lamp.txt`",
                "- `review-" + first.id().value() + "-1`, fixed: [error, fix] lamp.txt:1: The lamp is fitted upside down.");
        assertThat(home.validations().get(first.id()).review().findings().getFirst().answer()).isEqualTo(FindingAnswer.fixed());
        assertThat(home.eventTypesOf(LAMP)).contains("FindingsAnswered");
    }

    @Test
    void tellsTheReviewerThatARepairWithoutItsFailingTestOrAReasonThatHoldsOrNamingNoOtherPlaceIsAFinding() throws IOException {
        committed("lamp.txt", "upside down\n", "HRN-3 Fit the lamp");
        validatedAndReviewed(UPSIDE_DOWN);
        committed("lamp.txt", "right way up\n", "HRN-3 Turn the lamp the right way up");
        home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(1), FindingAnswer.fixed(), byTheWorker());

        String brief = reviewBriefOnceLaunched(validate());

        assertThat(brief.lines()).contains("A repair without a test that fails without it is a finding, unless its commit message says why no test"
                + " can show it and that reason holds, and so is a repair whose commit message names no other place that holds the same rule where one"
                + " exists.");
    }

    @Test
    void acceptsAFixWhoseCommitHoldsNoTestAndNamesNoOtherPlace() throws IOException {
        committed("lamp.txt", "upside down\n", "HRN-3 Fit the lamp");
        Validation reviewed = validatedAndReviewed(UPSIDE_DOWN);
        committed("lamp.txt", "right way up\n", "HRN-3 Turn the lamp the right way up");

        home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(1), FindingAnswer.fixed(), byTheWorker());

        assertThat(home.validations().get(reviewed.id()).review().findings()).extracting(Finding::answer).containsExactly(FindingAnswer.fixed());
    }

    @Test
    void refusesADismissalWithoutAReasonAFixWithoutACommitOnTopAndAValidationBeforeEveryFixIsAnswered() throws IOException {
        committed("lamp.txt", "upside down\n", "HRN-3 Fit the lamp");
        Validation reviewed = validatedAndReviewed(UPSIDE_DOWN);

        assertThatThrownBy(() -> home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(1), FindingAnswer.dismissed(" "), byTheWorker()))
                .isInstanceOf(Refusal.class)
                .hasMessageContaining("A dismissal carries the reason")
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.VALIDATION_ANSWER);
        assertThatThrownBy(() -> home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(1), FindingAnswer.fixed(), byTheWorker()))
                .isInstanceOf(Refusal.class)
                .hasMessageContaining("commit the fix on top of it first");
        committed("lamp.txt", "right way up\n", "HRN-3 Turn the lamp the right way up");
        assertThatThrownBy(this::validate)
                .isInstanceOf(Refusal.class)
                .hasMessageContaining("review-" + reviewed.id().value() + "-1 awaits its answer")
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.VALIDATION_ANSWER);
        assertThat(home.validations().of(LAMP)).hasSize(1);
    }

    @Test
    void refusesAnAnswerThatNamesNoFinding() throws IOException {
        committed("lamp.txt", "upside down\n", "HRN-3 Fit the lamp");
        validatedAndReviewed(UPSIDE_DOWN);

        assertThatThrownBy(() -> home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(), FindingAnswer.dismissed("Not mine."), byTheWorker()))
                .isInstanceOf(Refusal.class)
                .hasMessage("An answer names the findings it answers by their numbers.");
    }

    @Test
    void turnsAFindingRaisedAgainAfterItsDismissalIntoTheCaptainsDecision() throws IOException {
        String fitted = committed("lamp.txt", "upside down\n", "HRN-3 Fit the lamp");
        Validation first = validatedAndReviewed(UPSIDE_DOWN);
        home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(1), FindingAnswer.dismissed("The intent asks for a hanging lamp."), byTheWorker());
        FindingKey dismissal = new FindingKey(first.id(), StageName.REVIEW, 1);

        Validation second = validate();
        String brief = reviewBriefOnceLaunched(second);
        Validation raisedAgain = reported(second, """
                {"findings": [{"severity": "error", "file": "lamp.txt", "line": 1, "description": "A hanging lamp still hangs the right way up.",
                  "action": "fix", "raisedAgain": "%s"}]}""".formatted(dismissal.text()));

        assertThat(second.head()).isEqualTo(fitted);
        assertThat(second.round()).isEqualTo(2);
        assertThat(second.scope()).isEqualTo(ReviewScope.deltaFrom(fitted));
        assertThat(brief).contains("`" + dismissal.text() + "`, dismissed because \"The intent asks for a hanging lamp.\"");
        Finding again = raisedAgain.review().findings().getFirst();
        assertThat(again.action()).isEqualTo(FindingAction.ASK_CAPTAIN);
        assertThat(again.raisedAgainAfter()).isEqualTo(dismissal);
        assertThat(home.inbox().allOf(LAMP)).last().extracting(InboxMessage::body).asString()
                .contains("1. [error, ask-captain, key review-" + second.id().value() + "-1, raised again after you dismissed " + dismissal.text() + "]");
        assertThatThrownBy(() -> home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(1), FindingAnswer.dismissed("Still hanging."),
                byTheWorker()))
                .isInstanceOf(Refusal.class)
                .hasMessageContaining("never yours to dismiss");
    }

    @Test
    void givesTheNextRoundTheRulesOfADismissedFindingsFileThoughItsDeltaTouchesNoFile() throws IOException {
        committed(".edi/review.md", "## `*.txt`\n\nA lamp hangs the right way up.\n", "HRN-3 Keep the review rules");
        committed("lamp.txt", "upside down\n", "HRN-3 Fit the lamp");
        validatedAndReviewed(UPSIDE_DOWN);
        home.answerFindings().answer(LAMP, StageName.REVIEW, List.of(1), FindingAnswer.dismissed("The intent asks for a hanging lamp."), byTheWorker());

        String brief = reviewBriefOnceLaunched(validate());

        assertThat(brief).contains("### `*.txt`\n\nA lamp hangs the right way up.")
                .doesNotContain("No section of the project's `.edi/review.md` applies to this change");
    }

    @Test
    void refusesAReportThatRaisesAgainAFindingNoRoundDismissed() throws IOException {
        committed("lamp.txt", "upside down\n", "HRN-3 Fit the lamp");
        Validation validation = validate();
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThatThrownBy(() -> home.reportReview().report(reviewer.validation(), """
                {"findings": [{"severity": "error", "description": "Dim.", "action": "fix", "raisedAgain": "review-%d-1"}]}"""
                .formatted(validation.id().value())))
                .isInstanceOf(Refusal.class)
                .hasMessageContaining("findings[0].raisedAgain names review-" + validation.id().value() + "-1, which no earlier round dismissed")
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.REVIEW_REPORT);
        assertThat(home.validations().get(validation.id()).review().isRunning()).isTrue();
    }

    @Test
    void stopsAHeadBehindItsTargetAtBaseSyncAndSteersItsWorkerOncePerMoveOfTheTarget() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        String moved = targetMoved("hull.txt", "HRN-2 Lay the hull");

        Validation behind = validate();
        committed("brass.txt", "polished\n", "HRN-3 Polish the brass");
        Validation stillBehind = validate();
        String movedAgain = targetMoved("mast.txt", "HRN-4 Raise the mast");
        validate();

        assertThat(behind.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(behind.stages()).extracting(stage -> stage.name()).containsExactly(StageName.BASE_SYNC);
        assertThat(behind.stage(StageName.BASE_SYNC).orElseThrow().findings()).singleElement().extracting(Finding::description).asString()
                .contains("origin/main moved to " + moved);
        assertThat(stillBehind.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(home.inbox().allOf(LAMP)).extracting(InboxMessage::body).satisfiesExactly(
                first -> assertThat(first).contains("origin/main moved to " + moved, "merge commit whose subject starts with HRN-3", "never a rebase"),
                second -> assertThat(second).contains("origin/main moved to " + movedAgain));
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.WORKING);
    }

    @Test
    void sendsNoSecondSteerForAMoveTheFollowedMergeAlreadySteeredItsWorkerAbout() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        String landed = targetMoved("hull.txt", "HRN-9 Lay the hull");
        home.inOneTransaction(() -> home.steerWorker().baseMovedUnder(LAMP, WorkKey.parse("HRN-3"), mergedInto("main", landed), Actor.CORE,
                TestHome.START));

        Validation behind = validate();

        assertThat(behind.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(home.inbox().allOf(LAMP)).singleElement().extracting(InboxMessage::body).asString()
                .contains("was merged into main", "merge commit whose subject starts with HRN-3");
    }

    @Test
    void neitherMovesNorSteersAgainAHandedOverTaskWhenTheFollowedMergeLandsTheMoveBaseSyncAlreadySteeredItsWorkerAbout() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        String landed = targetMoved("hull.txt", "HRN-9 Lay the hull");
        validate();
        home.workerInbox().acknowledge(worker.id(), 1);
        Handovers.delivered(home, worker.id());
        TaskStage handedOver = home.tasks().get(LAMP).stage();

        home.inOneTransaction(() -> home.steerWorker().baseMovedUnder(LAMP, WorkKey.parse("HRN-3"), mergedInto("main", landed), Actor.CORE,
                home.clock().now()));

        assertThat(handedOver.isHandedOver()).isTrue();
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(handedOver);
        assertThat(home.inbox().allOf(LAMP)).singleElement().extracting(InboxMessage::body).asString()
                .contains("origin/main moved to " + landed);
    }

    @Test
    void reviewsOnlyTheResolutionOfAMergeOfTheTargetAndTheCommitsAfterItWhileVerifyRunsInFull() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        String reviewed = validatedAndReviewed(NO_FINDINGS).head();
        targetMoved("lamp.txt", "HRN-2 Fit a copper lamp", "copper\n");
        validate();
        String resolved = mergedTheTargetResolving("lamp.txt", "brass and copper\n");
        String afterIt = committed("hull.txt", "oak\n", "HRN-3 Make the hull pass with the copper lamp");

        Validation conflictFix = validate();
        String brief = reviewBriefOnceLaunched(conflictFix);
        home.verifyTheQueuedValidations();

        assertThat(conflictFix.scope()).isEqualTo(ReviewScope.conflictFix(reviewed, resolved));
        assertThat(conflictFix.round()).isEqualTo(2);
        assertThat(brief).contains("git show --cc " + resolved, "git diff " + resolved + " " + afterIt, "- `hull.txt`", "- `lamp.txt`");
        assertThat(home.validations().get(conflictFix.id()).verify().evidence()).allSatisfy(evidence -> assertThat(evidence.isRecorded()).isTrue())
                .extracting(evidence -> evidence.command().check()).containsExactly(VerifyCheck.QUICK_CHECKS, VerifyCheck.PUBLISH_CHECK);
    }

    @Test
    void keepsTheReviewsApprovalWhenACleanMergeOfTheTargetChangesNothingTheReviewReads() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Validation approved = validatedAndReviewed(NO_FINDINGS);
        targetMoved("hull.txt", "HRN-2 Lay the hull");
        home.fetchesTheOriginOf("harness");
        FixtureRepository.at(copy()).run("fetch", "--quiet", "origin");
        FixtureRepository.at(copy()).run("merge", "--quiet", "--no-ff", "-m", "HRN-3 Merge origin/main", "origin/main");

        Validation merged = validate();

        assertThat(merged.scope().kind()).isEqualTo(ReviewScope.Kind.CONFLICT_FIX);
        assertThat(merged.round()).isEqualTo(approved.nextRound());
        assertThat(merged.review().state()).isEqualTo(StageState.PASSED);
        assertThat(home.reviewers().awaitingTheirReviewer()).doesNotContain(merged.id());
        assertThat(merged.verify().isRunning()).isTrue();
    }

    private static MergeRequestView mergedInto(String target, String landed) {
        MergeRequestAddress address = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 9);
        return new MergeRequestView(address, MergeRequestState.MERGED, false, "feature/HRN-9", target, landed, HeadChecks.UNDECIDED, Mergeability.UNDECIDED, landed,
                TestHome.START, List.of());
    }

    private Actor byTheWorker() {
        return Actor.worker(worker.id());
    }

    private Validation validate() {
        return home.startValidation().validateTheCopyOf(LAMP, byTheWorker());
    }

    private Validation validatedAndReviewed(String report) {
        Validation validation = validate();
        home.verifyTheQueuedValidations();
        home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        return reported(validation, report);
    }

    private Validation reported(Validation validation, String report) {
        return home.reportReview().report(validation.id(), report);
    }

    private String reviewBriefOnceLaunched(Validation validation) throws IOException {
        home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        return Files.readString(home.workersRoot().validationDirectory(LAMP, validation.id()).resolve("review.md"));
    }

    private Path copy() {
        return home.workersRoot().copyOf(HARNESS, LAMP);
    }

    private String committed(String file, String content, String subject) throws IOException {
        return FixtureRepository.at(copy()).write(file, content).commit(subject).head();
    }

    private String targetMoved(String file, String subject) throws IOException {
        return targetMoved(file, subject, subject + "\n");
    }

    private String targetMoved(String file, String subject, String content) throws IOException {
        return FixtureRepository.at(directory.resolve("upstream/harness")).write(file, content).commit(subject).head();
    }

    private String mergedTheTargetResolving(String file, String resolution) throws IOException {
        FixtureRepository repository = FixtureRepository.at(copy());
        home.fetchesTheOriginOf("harness");
        repository.run("fetch", "--quiet", "origin");
        try {
            repository.run("merge", "--quiet", "--no-ff", "-m", "HRN-3 Merge origin/main", "origin/main");
        } catch (IOException conflicted) {
            repository.write(file, resolution).run("add", file);
            repository.run("commit", "--quiet", "--no-edit");
        }
        return repository.head();
    }
}
