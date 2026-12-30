package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.StandInGitServer;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ChecksStageTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final String QUICK_CHECKS = "./mvnw -B -ntp test -Pfast";
    private static final String DELIVERY_NOTE = "The brass lamp hangs at the bow.\n\n## After the merge\n\nNothing.\n";

    @TempDir
    private Path directory;

    private TestHome home;
    private StandInGitServer forge;
    private Worker worker;

    @BeforeEach
    void dispatchAShipWhoseProjectsRepositoryIsServedByAStandInForge() throws IOException {
        assumeTrue(StandInGitServer.canServe(), "git http-backend is not installed, so no forge can be stood in for a push");
        home = WorkerFixtures.homeWithProjects(directory);
        home.buildingWith(new RecordingProjectBuild(home.clock()));
        forge = StandInGitServer.serving(directory.resolve("upstream/harness"), "example-owner/harness");
        projectValidatedBy("edi");
        FixtureRepository.at(home.registry().entryOf(HARNESS).projectClone()).run("remote", "set-url", "--push", "origin", forge.url());
        worker = WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
    }

    @AfterEach
    void stopTheForgeAndTheQueue() {
        if (forge != null) {
            forge.close();
            home.validationQueue().close();
        }
    }

    @Test
    void marksTheRequestReadyOnceItsChecksPassAtThePublishedHeadAndTheReadyGuardThenReadsItReady() throws IOException {
        Validation validation = published();
        MergeRequestAddress request = requestAddress();
        home.forge().showsTheChecksOf(request, HeadChecks.PASSED);
        home.forge().showsTheMergeabilityOf(request, Mergeability.MERGEABLE);

        deliveryRound(home);
        reportedDone();

        Validation ready = home.validations().get(validation.id());
        assertThat(home.forge().markedReady()).containsExactly(request);
        assertThat(ready.outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(ready.checks().state()).isEqualTo(StageState.PASSED);
        assertThat(ready.checks().findings()).isEmpty();
        assertThat(home.deliveries().of(LAMP)).hasValueSatisfying(delivery -> assertThat(delivery.draft()).isFalse());
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.READY);
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("StageFinished", "ValidationPassed", "StageChanged");
    }

    @Test
    void refusesTheDoneWhileItsChecksAreReadAndTellsTheWorkerOnceTheValidationPassed() throws IOException {
        Validation validation = published();
        MergeRequestAddress request = requestAddress();

        assertThatThrownBy(this::reportedDone).isInstanceOf(Refusal.class).hasMessageContaining("its validation is still running");
        home.forge().showsTheChecksOf(request, HeadChecks.PASSED);
        home.forge().showsTheMergeabilityOf(request, Mergeability.MERGEABLE);
        deliveryRound(home);

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.WORKING);
        assertThat(home.inbox().allOf(LAMP)).extracting(InboxMessage::body).last().asString()
                .startsWith(validation.id() + " passed at " + validation.head() + ": I published that head and marked its merge request ready for review.")
                .contains("Report done with the merge request's full URL");
    }

    @Test
    void endsWithTheReadyMarkSoNothingKeepsWatchingTheRequest() throws IOException {
        published();
        MergeRequestAddress request = requestAddress();
        home.forge().showsTheChecksOf(request, HeadChecks.PASSED);
        home.forge().showsTheMergeabilityOf(request, Mergeability.MERGEABLE);
        deliveryRound(home);
        home.forge().showsTheChecksOf(request, HeadChecks.FAILED);

        deliveryRound(home);

        assertThat(home.validations().readingTheirChecks()).isEmpty();
        assertThat(home.forge().markedReady()).containsExactly(request);
        assertThat(home.inbox().allOf(LAMP)).extracting(InboxMessage::body).noneMatch(body -> body.contains("checks of"));
    }

    @Test
    void marksNothingWhileTheChecksArePendingAndReadsThemAgainAfterACoreRestart() throws IOException {
        Validation validation = published();
        String published = validation.head();
        deliveryRound(home);
        boolean stillReadingBeforeTheStop = home.validations().get(validation.id()).isReadingItsChecks();

        TestHome restarted = home.restarted();
        MergeRequestView request = restarted.forge().opensADraft(registeredForge(restarted), BRANCH, new BaseBranch("main"), published);
        restarted.forge().showsTheChecksOf(request.address(), HeadChecks.PASSED);
        restarted.forge().showsTheMergeabilityOf(request.address(), Mergeability.MERGEABLE);
        deliveryRound(restarted);

        assertThat(stillReadingBeforeTheStop).isTrue();
        assertThat(home.forge().markedReady()).isEmpty();
        assertThat(restarted.forge().markedReady()).containsExactly(request.address());
        assertThat(restarted.validations().get(validation.id()).outcome()).isEqualTo(ValidationOutcome.PASSED);
    }

    @Test
    void sendsAFailingCheckBackToTheWorkerAsAFixFindingAndMarksNothing() throws IOException {
        Validation validation = published();
        MergeRequestAddress request = requestAddress();
        home.forge().showsTheChecksOf(request, HeadChecks.FAILED);
        home.forge().showsTheMergeabilityOf(request, Mergeability.MERGEABLE);

        deliveryRound(home);

        Validation failed = home.validations().get(validation.id());
        assertThat(failed.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(failed.checks().findings()).singleElement().satisfies(finding -> {
            assertThat(finding.action()).isEqualTo(FindingAction.FIX);
            assertThat(finding.description()).startsWith("The checks of " + request + " fail at " + validation.head());
        });
        assertThat(failed.findingsAwaitingTheirFix()).as("the next head answers it").isEmpty();
        assertThat(home.forge().markedReady()).isEmpty();
        assertThat(home.inbox().allOf(LAMP)).extracting(InboxMessage::body).last().asString()
                .contains("the checks of " + request + " fail at " + validation.head(), "commit on top, never by rewriting history", "edi validate");
        assertThat(home.tasks().get(LAMP).stage()).as("a done waits for the validation, so nothing was handed over").isEqualTo(TaskStage.WORKING);
    }

    @Test
    void sendsAConflictWithTheTargetBackThroughTheMergeTheTargetSteerAndRewritesNothing() throws IOException {
        Validation validation = published();
        MergeRequestAddress request = requestAddress();
        String moved = FixtureRepository.at(directory.resolve("upstream/harness")).write("lamp.txt", "copper\n").commit("HRN-2 Fit a copper lamp").head();
        home.forge().showsTheMergeabilityOf(request, Mergeability.CONFLICTING);

        deliveryRound(home);
        deliveryRound(home);

        Validation failed = home.validations().get(validation.id());
        assertThat(failed.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(failed.checks().findings()).singleElement().satisfies(finding -> {
            assertThat(finding.action()).isEqualTo(FindingAction.FIX);
            assertThat(finding.description()).isEqualTo(request + " conflicts with origin/main at " + moved + ": merge it into the branch with a"
                    + " merge commit, never a rebase, and validate again.");
        });
        assertThat(home.inbox().allOf(LAMP)).extracting(InboxMessage::body).filteredOn(body -> body.contains("moved to"))
                .singleElement().asString().contains("origin/main moved to " + moved, "merge commit whose subject starts with HRN-3", "never a rebase");
        assertThat(upstreamBranchHead()).as("nothing rebased or forced the published branch").isEqualTo(validation.head());
        assertThat(home.forge().markedReady()).isEmpty();
        assertThat(home.tasks().get(LAMP).stage()).as("a done waits for the validation, so nothing was handed over").isEqualTo(TaskStage.WORKING);
    }

    @Test
    void waitsForAnotherReadingOfAConflictTheForgeShowsWhileThePublishedHeadHoldsItsTarget() throws IOException {
        Validation validation = published();
        home.forge().showsTheMergeabilityOf(requestAddress(), Mergeability.CONFLICTING);

        deliveryRound(home);

        assertThat(home.validations().get(validation.id()).isReadingItsChecks()).isTrue();
        assertThat(home.inbox().allOf(LAMP)).extracting(InboxMessage::body).noneMatch(body -> body.contains("moved to"));
    }

    @Test
    void marksTheRequestReadyAfterVerifyAndPublishWithoutReadingAnyCheckWhereTheProjectsCiDoesNotRun() throws IOException {
        projectValidatedBy("edi", "ciRuns: false");
        Validation validation = published();
        MergeRequestAddress request = requestAddress();
        home.forge().showsTheChecksOf(request, HeadChecks.FAILED);
        home.forge().showsTheMergeabilityOf(request, Mergeability.MERGEABLE);

        deliveryRound(home);

        Validation ready = home.validations().get(validation.id());
        assertThat(ready.outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(ready.keyedFindings()).isEmpty();
        assertThat(home.forge().markedReady()).containsExactly(request);
    }

    @Test
    void readsTheChecksInShadowWithoutMarkingTheRequestReadyOrTellingTheWorker() throws IOException {
        projectValidatedBy("shadow");
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView request = home.forge().opensADraft(registeredForge(home), BRANCH, new BaseBranch("main"), head);
        home.pipeline().runs(BRANCH, new PipelineRun("RUN-1", "running", "review", false, head, null, false));
        home.observePipelines().observe();
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();
        home.publishStage().publishTheValidatedHeads();
        home.forge().showsTheChecksOf(request.address(), HeadChecks.FAILED);
        home.forge().showsTheMergeabilityOf(request.address(), Mergeability.MERGEABLE);

        deliveryRound(home);

        Validation shadow = home.validations().latestOf(LAMP).orElseThrow();
        assertThat(shadow.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(shadow.checks().findings()).singleElement().satisfies(finding -> assertThat(finding.description()).startsWith("The checks of"));
        assertThat(home.forge().markedReady()).isEmpty();
        assertThat(home.inbox().allOf(LAMP)).isEmpty();
    }

    @Test
    void stopsReadingTheChecksOfARequestClosedBeforeTheyPassed() throws IOException {
        Validation validation = published();
        home.forge().closes(requestAddress());

        deliveryRound(home);

        Validation stopped = home.validations().get(validation.id());
        assertThat(stopped.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(stopped.checks().findings()).singleElement().satisfies(finding -> {
            assertThat(finding.description()).isEqualTo("Checks could not run: " + requestAddress() + " is closed, so its checks are no longer read");
            assertThat(finding.action()).isEqualTo(FindingAction.NOTE);
        });
        assertThat(home.forge().markedReady()).isEmpty();
    }

    @Test
    void endsTheChecksOfADroppedTaskWithoutMarkingItsRequestReady() throws IOException {
        Validation validation = published();
        MergeRequestAddress request = requestAddress();
        home.forge().showsTheChecksOf(request, HeadChecks.PASSED);
        home.forge().showsTheMergeabilityOf(request, Mergeability.MERGEABLE);
        home.followMerges().watchTheOpenDrafts();
        home.runtime().close(worker.window());
        home.dropTask().drop(new TaskReference.ById(LAMP), true, captainSays("Drop fit-lamp and its work."), Actor.PRIMARY);

        deliveryRound(home);

        Validation stopped = home.validations().get(validation.id());
        assertThat(stopped.checks().state()).isEqualTo(StageState.FAILED);
        assertThat(stopped.checks().findings()).singleElement().satisfies(finding -> {
            assertThat(finding.description()).isEqualTo("Checks could not run: fit-lamp is dropped, so the checks of its request are no longer read");
            assertThat(finding.action()).isEqualTo(FindingAction.NOTE);
        });
        assertThat(home.validations().readingTheirChecks()).isEmpty();
        assertThat(home.forge().markedReady()).isEmpty();
    }

    private void projectValidatedBy(String validation, String... settings) throws IOException {
        String[] all = new String[settings.length + 2];
        all[0] = "validation: " + validation;
        all[1] = "quickChecks: " + QUICK_CHECKS;
        System.arraycopy(settings, 0, all, 2, settings.length);
        WorkerFixtures.harnessOnTheForgeAt(home, forge.host(), all).queueingValidationsByHand();
    }

    private Validation published() throws IOException {
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);
        Validation validation = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();
        home.forge().pushed(BRANCH, head);
        home.publishStage().publishTheValidatedHeads();
        assertThat(home.validations().get(validation.id()).isReadingItsChecks()).isTrue();
        return validation;
    }

    private void reportedDone() {
        home.inbox().unacknowledgedOf(LAMP).forEach(message -> home.workerInbox().acknowledge(worker.id(), message.number()));
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, requestAddress().url());
    }

    private String committed(String file, String content, String subject) throws IOException {
        return FixtureRepository.at(home.workersRoot().copyOf(HARNESS, LAMP)).write(file, content).commit(subject).head();
    }

    private void reviewedWithoutFindings() {
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.reportReview().report(reviewer.validation(), "{\"findings\": []}");
    }

    private CallingSession captainSays(String words) {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(session, PromptId.UNNAMED, words, null);
        CallingSession calling = new CallingSession(session);
        home.captainsWord().record(calling, new Citation.Verbatim(words), new TaskReference.ById(LAMP), null, null, Actor.PRIMARY);
        return calling;
    }

    private MergeRequestAddress requestAddress() {
        return home.deliveries().of(LAMP).orElseThrow().address();
    }

    private static void deliveryRound(TestHome round) {
        round.followMerges().watchTheOpenDrafts();
        round.checksStage().readThePublishedRequests();
    }

    private static RegisteredForge registeredForge(TestHome on) {
        return on.registry().entryOf(HARNESS).requireForge();
    }

    private String upstreamBranchHead() throws IOException {
        return FixtureRepository.at(directory.resolve("upstream/harness")).run("rev-parse", "refs/heads/" + BRANCH).strip();
    }
}
