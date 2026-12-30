package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ValidationRole;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.validation.VerifyCheck;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ValidationsTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId BUOY = new TaskId("paint-buoy");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final String QUICK_CHECKS = "./mvnw -B -ntp test -Pfast";
    private static final String NATIVE_BUILD = "./mvnw -B -Pnative,quick-build verify";
    private static final String SHADOW = "validation: shadow";

    @TempDir
    private Path directory;

    private TestHome home;
    private RecordingProjectBuild build;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        build = new RecordingProjectBuild(home.clock());
        home.buildingWith(build);
    }

    @AfterEach
    void stopTheQueue() {
        home.validationQueue().close();
    }

    @Test
    void shadowsTheHeadANoMistakesRunValidatesAndKeepsTheEvidenceOfEachCheck() throws IOException {
        WorkerFixtures.harnessWith(home, SHADOW, "quickChecks: " + QUICK_CHECKS).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        String head = committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp");

        pipelineValidates(LAMP, head, "review");
        pipelineValidates(LAMP, head, "test");
        home.verifyTheQueuedValidations();
        reviewedWithoutFindingsPublishedAndShownReady(home);

        Validation validation = onlyValidationOf(LAMP);
        assertThat(validation.role()).isEqualTo(ValidationRole.SHADOW);
        assertThat(validation.head()).isEqualTo(head);
        assertThat(validation.target()).isEqualTo(new BaseBranch("main"));
        assertThat(validation.baseCommit()).isEqualTo(originMain());
        assertThat(validation.intent().text()).contains("## Captain's intent");
        assertThat(validation.outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(validation.verify().state()).isEqualTo(StageState.PASSED);
        assertThat(validation.verify().evidence()).extracting(evidence -> evidence.command().check())
                .containsExactly(VerifyCheck.QUICK_CHECKS, VerifyCheck.PUBLISH_CHECK);
        assertThat(validation.verify().evidence()).allSatisfy(ValidationsTest::recordedWithItsLog);
        assertThat(validation.verify().evidence().getFirst().duration()).isEqualTo(Duration.ofMinutes(3));
        assertThat(build.commandsRun()).containsExactly(QUICK_CHECKS);
        assertThat(build.worktreesRunIn()).containsExactly(home.home().pinnedWorktreeOf(validation.id()));
        assertThat(home.home().pinnedWorktreeOf(validation.id())).doesNotExist();
        assertThat(validation.review().state()).isEqualTo(StageState.PASSED);
        assertThat(validation.publish().state()).isEqualTo(StageState.PASSED);
        assertThat(validation.checks().state()).isEqualTo(StageState.PASSED);
        assertThat(home.forge().markedReady()).isEmpty();
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("ValidationStarted", "StageFinished", "ReviewerLaunched", "StageFinished",
                "StageFinished", "StageFinished", "ValidationPassed").doesNotContain("FindingsRaised", "DraftOpened");
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.WORKING);
        assertThat(home.inbox().allOf(LAMP)).isEmpty();
    }

    @Test
    void failsTheStageWithAFindingForEachFailedCheck() throws IOException {
        WorkerFixtures.harnessWith(home, SHADOW, "quickChecks: " + QUICK_CHECKS).queueingValidationsByHand();
        build.exiting(QUICK_CHECKS, 1);
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");

        pipelineValidates(LAMP, committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp"), "review");
        home.verifyTheQueuedValidations();
        ValidationOutcome whileReviewing = onlyValidationOf(LAMP).outcome();
        reviewedWithoutFindingsPublishedAndShownReady(home);

        Validation validation = onlyValidationOf(LAMP);
        assertThat(whileReviewing).isEqualTo(ValidationOutcome.RUNNING);
        assertThat(validation.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(validation.verify().findings()).extracting(Finding::action).containsExactly(FindingAction.FIX);
        assertThat(validation.verify().findings()).extracting(Finding::description)
                .containsExactly("the quick checks exited 1; its output is in " + validation.verify().evidence().getFirst().log());
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("ValidationStarted", "StageFinished", "FindingsRaised", "ValidationFailed");
    }

    @Test
    void runsTheFullLocalBuildWhereTheProjectsCiDoesNotRun() throws IOException {
        WorkerFixtures.harnessWith(home, SHADOW, "ciRuns: false", "quickChecks: " + QUICK_CHECKS, "nativeBuild: " + NATIVE_BUILD)
                .queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");

        pipelineValidates(LAMP, committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp"), "review");
        home.verifyTheQueuedValidations();

        assertThat(build.commandsRun()).containsExactly("true", NATIVE_BUILD);
        assertThat(onlyValidationOf(LAMP).verify().evidence()).extracting(evidence -> evidence.command().check())
                .containsExactly(VerifyCheck.VERIFY, VerifyCheck.NATIVE_BUILD, VerifyCheck.PUBLISH_CHECK);
    }

    @Test
    void validatesNothingOnAProjectNoMistakesValidates() throws IOException {
        WorkerFixtures.harnessWith(home, "quickChecks: " + QUICK_CHECKS).queueingValidationsByHand();
        Worker worker = WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");

        pipelineValidates(LAMP, committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp"), "review");

        assertThat(home.validations().of(LAMP)).isEmpty();
        assertThatThrownBy(() -> home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id())))
                .isInstanceOf(Refusal.class)
                .hasMessageContaining("validated by no-mistakes")
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.VALIDATED_BY_EDI);
    }

    @Test
    void targetsTheBranchItsRequestIsStackedOn() throws IOException {
        WorkerFixtures.harnessWith(home, SHADOW).queueingValidationsByHand();
        String stackedOnHead = FixtureRepository.at(directory.resolve("upstream/harness")).branch("feature/HRN-2")
                .write("hull.txt", "oak\n").commit("HRN-2 Lay the hull").head();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        FixtureRepository.at(copyOf(LAMP)).run("fetch", "--quiet", "origin");
        FixtureRepository.at(copyOf(LAMP)).run("merge", "--quiet", "--no-ff", "-m", "HRN-3 Merge the hull", "origin/feature/HRN-2");
        String head = committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp");
        requestStackedOn(LAMP, "feature/HRN-2", head);

        pipelineValidates(LAMP, head, "review");

        Validation validation = onlyValidationOf(LAMP);
        assertThat(validation.target()).isEqualTo(new BaseBranch("feature/HRN-2"));
        assertThat(validation.baseCommit()).isEqualTo(stackedOnHead);
        assertThat(validation.verify().evidence().getLast().command().commandLine()).isEqualTo("edi publish-check --range " + stackedOnHead + ".." + head);
    }

    @Test
    void refusesAHeadThatWouldDropACommitTheValidationBeforeItValidated() throws IOException {
        WorkerFixtures.harnessWith(home, "validation: edi").queueingValidationsByHand();
        Worker worker = WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        String fitted = committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp");
        String polished = committed(LAMP, "brass.txt", "HRN-3 Polish the brass");
        Validation first = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        FixtureRepository.at(copyOf(LAMP)).run("reset", "--quiet", "--hard", "HEAD~2");
        committed(LAMP, "mast.txt", "HRN-3 Raise the mast");

        assertThatThrownBy(() -> home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id())))
                .isInstanceOf(Refusal.class)
                .hasMessageContaining(fitted.substring(0, 12) + " \"HRN-3 Fit the lamp\"")
                .hasMessageContaining(polished.substring(0, 12) + " \"HRN-3 Polish the brass\"")
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.VALIDATION_LINEAGE);
        assertThat(home.validations().of(LAMP)).containsExactly(first);
        assertThat(first.role()).isEqualTo(ValidationRole.RECORD);
    }

    @Test
    void supersedesAValidationStillRunningWhenTheNextHeadIsValidated() throws IOException {
        WorkerFixtures.harnessWith(home, SHADOW, "quickChecks: " + QUICK_CHECKS).queueingValidationsByHand();
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        pipelineValidates(LAMP, committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp"), "review");
        String next = committed(LAMP, "brass.txt", "HRN-3 Polish the brass");

        pipelineValidates(LAMP, next, "review");
        home.verifyTheQueuedValidations();
        reviewedWithoutFindingsPublishedAndShownReady(home);

        assertThat(home.validations().of(LAMP)).extracting(Validation::outcome).containsExactly(ValidationOutcome.SUPERSEDED, ValidationOutcome.PASSED);
        assertThat(build.worktreesRunIn()).containsExactly(home.home().pinnedWorktreeOf(new ValidationId(2)));
    }

    @Test
    void finishesTheStageFromItsRecordAfterACoreStopRunningAgainOnlyTheCommandCutShort() throws IOException {
        WorkerFixtures.harnessWith(home, SHADOW, "ciRuns: false", "nativeBuild: " + NATIVE_BUILD).queueingValidationsByHand();
        build.stoppingTheCoreDuring(NATIVE_BUILD);
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        pipelineValidates(LAMP, committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp"), "review");

        assertThatThrownBy(home::verifyTheQueuedValidations).isInstanceOf(ProgramFailure.class);
        assertThat(Thread.interrupted()).as("the stop interrupts the thread that runs the stage").isTrue();
        List<CommandEvidence> cutShort = onlyValidationOf(LAMP).verify().evidence();
        TestHome restarted = home.restarted().buildingWith(build).queueingValidationsByHand();
        restarted.validationQueue().resumeTheUnfinished();
        restarted.verifyTheQueuedValidations();
        reviewedWithoutFindingsPublishedAndShownReady(restarted);

        assertThat(cutShort).extracting(CommandEvidence::isRecorded).containsExactly(true, false, false);
        assertThat(cutShort.get(1).started()).isNotNull();
        assertThat(build.commandsRun()).containsExactly("true", NATIVE_BUILD, NATIVE_BUILD);
        Validation finished = restarted.validations().latestOf(LAMP).orElseThrow();
        assertThat(finished.outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(finished.verify().evidence()).allSatisfy(ValidationsTest::recordedWithItsLog);
        assertThat(finished.verify().evidence().getFirst()).isEqualTo(cutShort.getFirst());
    }

    @Test
    void discardsThePinnedWorktreeOfAValidationACoreStopCutShortOnceANewerHeadSupersedesIt() throws IOException {
        WorkerFixtures.harnessWith(home, SHADOW, "ciRuns: false", "nativeBuild: " + NATIVE_BUILD).queueingValidationsByHand();
        build.stoppingTheCoreDuring(NATIVE_BUILD);
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        pipelineValidates(LAMP, committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp"), "review");
        assertThatThrownBy(home::verifyTheQueuedValidations).isInstanceOf(ProgramFailure.class);
        assertThat(Thread.interrupted()).as("the stop interrupts the thread that runs the stage").isTrue();
        Path cutShort = home.home().pinnedWorktreeOf(new ValidationId(1));
        boolean keptForTheResume = cutShort.toFile().isDirectory();
        home = home.restarted().buildingWith(build).queueingValidationsByHand();

        pipelineValidates(LAMP, committed(LAMP, "brass.txt", "HRN-3 Polish the brass"), "review");
        home.verifyTheQueuedValidations();
        reviewedWithoutFindingsPublishedAndShownReady(home);

        assertThat(keptForTheResume).isTrue();
        assertThat(home.validations().of(LAMP)).extracting(Validation::outcome).containsExactly(ValidationOutcome.SUPERSEDED, ValidationOutcome.PASSED);
        assertThat(cutShort).doesNotExist();
        assertThat(FixtureRepository.at(projectClone()).run("worktree", "list", "--porcelain")).doesNotContain(cutShort.toString());
        assertThat(build.commandsRun()).containsExactly("true", NATIVE_BUILD, "true", NATIVE_BUILD);
    }

    @Test
    void leavesTheValidationRunningWithItsPinnedWorktreeWhenTheCoreStopsAfterItsLastExitIsRecorded() throws IOException {
        WorkerFixtures.harnessWith(home, SHADOW, "ciRuns: false", "nativeBuild: " + NATIVE_BUILD).queueingValidationsByHand();
        build.stoppingTheCoreDuring(NATIVE_BUILD);
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        pipelineValidates(LAMP, committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp"), "review");
        assertThatThrownBy(home::verifyTheQueuedValidations).isInstanceOf(ProgramFailure.class);
        assertThat(Thread.interrupted()).as("the stop interrupts the thread that runs the stage").isTrue();
        everyExitRecorded(LAMP);
        Path pinned = home.home().pinnedWorktreeOf(new ValidationId(1));
        TestHome restarted = home.restarted().buildingWith(build).queueingValidationsByHand();
        restarted.validationQueue().resumeTheUnfinished();

        Thread.currentThread().interrupt();
        restarted.verifyTheQueuedValidations();
        boolean stoppedWithTheCore = Thread.interrupted();
        ValidationOutcome afterTheStop = restarted.validations().latestOf(LAMP).orElseThrow().outcome();
        boolean keptAfterTheStop = pinned.toFile().isDirectory();
        restarted.validationQueue().resumeTheUnfinished();
        restarted.verifyTheQueuedValidations();
        boolean keptForTheReview = pinned.toFile().isDirectory();
        reviewedWithoutFindingsPublishedAndShownReady(restarted);

        assertThat(stoppedWithTheCore).isTrue();
        assertThat(keptForTheReview).isTrue();
        assertThat(afterTheStop).isEqualTo(ValidationOutcome.RUNNING);
        assertThat(keptAfterTheStop).isTrue();
        assertThat(restarted.validations().latestOf(LAMP).orElseThrow().outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(pinned).doesNotExist();
        assertThat(build.commandsRun()).containsExactly("true", NATIVE_BUILD);
    }

    @Test
    void runsTheVerifyCommandsOfTwoValidationsOneAfterTheOther() throws IOException, InterruptedException {
        WorkerFixtures.harnessWith(home, SHADOW, "quickChecks: " + QUICK_CHECKS);
        build.holdingTheFirstRun().expectingRuns(2);
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        WorkerFixtures.dispatchedShip(home, BUOY.value(), "HRN-4");

        pipelineValidates(LAMP, committed(LAMP, "lamp.txt", "HRN-3 Fit the lamp"), "review");
        build.awaitTheHeldRun();
        pipelineValidates(BUOY, committed(BUOY, "buoy.txt", "HRN-4 Paint the buoy"), "review");
        build.releaseTheHeldRun();
        build.awaitTheExpectedRuns();

        assertThat(build.mostRunsAtOnce()).isEqualTo(1);
        assertThat(build.worktreesRunIn())
                .containsExactly(home.home().pinnedWorktreeOf(new ValidationId(1)), home.home().pinnedWorktreeOf(new ValidationId(2)));
    }

    private Path copyOf(TaskId task) {
        return home.workersRoot().copyOf(HARNESS, task);
    }

    private String committed(TaskId task, String file, String subject) throws IOException {
        return FixtureRepository.at(copyOf(task)).write(file, subject + "\n").commit(subject).head();
    }

    private void pipelineValidates(TaskId task, String head, String step) {
        home.pipeline().runs(home.dispatches().of(task).orElseThrow().branch(),
                new PipelineRun("RUN-" + head.substring(0, 8), "running", step, false, head, null, false));
        home.observePipelines().observe();
    }

    private void requestStackedOn(TaskId task, String target, String head) {
        RegisteredForge forge = home.registry().entryOf(HARNESS).requireForge();
        MergeRequestView view = home.forge().opensADraft(forge, home.dispatches().of(task).orElseThrow().branch(), new BaseBranch(target), head);
        home.deliveries().save(Delivery.of(task, view, new BaseBranch("main"), TestHome.START));
    }

    private void everyExitRecorded(TaskId task) {
        Validation validation = home.validations().latestOf(task).orElseThrow();
        ValidationStage verify = validation.verify();
        for (CommandEvidence unrecorded : verify.commandsToRun()) {
            verify = verify.withEvidence(unrecorded.startedAt(TestHome.START).exitedWith(0, TestHome.START.plusSeconds(1)));
        }
        home.validations().save(validation.withStage(verify));
    }

    private static void reviewedWithoutFindingsPublishedAndShownReady(TestHome reviewing) {
        Reviewer reviewer = reviewing.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        reviewing.reportReview().report(reviewer.validation(), "{\"findings\": []}");
        reviewing.publishStage().publishTheValidatedHeads();
        Validation published = reviewing.validations().get(reviewer.validation());
        RegisteredForge forge = reviewing.registry().entryOf(HARNESS).requireForge();
        MergeRequestView request = reviewing.forge().opensADraft(forge, BranchName.parse("feature/HRN-3"), new BaseBranch("main"), published.head());
        reviewing.forge().showsTheChecksOf(request.address(), HeadChecks.PASSED);
        reviewing.forge().showsTheMergeabilityOf(request.address(), Mergeability.MERGEABLE);
        reviewing.followMerges().followTheRequestOf(published.task());
        reviewing.checksStage().readThePublishedRequests();
    }

    private Validation onlyValidationOf(TaskId task) {
        assertThat(home.validations().of(task)).hasSize(1);
        return home.validations().latestOf(task).orElseThrow();
    }

    private String originMain() throws IOException {
        return FixtureRepository.at(projectClone()).run("rev-parse", "origin/main").strip();
    }

    private Path projectClone() {
        return home.home().root().resolve("projects/harness");
    }

    private static void recordedWithItsLog(CommandEvidence evidence) {
        assertThat(evidence.isRecorded()).isTrue();
        assertThat(evidence.exit()).isZero();
        assertThat(evidence.duration()).isNotNull();
        assertThat(Path.of(evidence.log())).exists();
    }
}
