package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationRole;
import io.github.ythibos.edi.domain.worker.DoneCheck;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.StandInGitServer;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ValidationOfRecordStagesTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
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
    void aValidationOfRecordStartedOnAReadyTaskMovesItToChangingNamingWhatMovesAndRefusesTheDoneWhileItRuns() throws IOException {
        projectValidatedBy("edi");
        validatedPublishedAndReady(committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        TaskStage before = stage();
        committed("brass.txt", "polished\n", "HRN-3 Polish the brass");

        Validation again = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));

        assertThat(before).isEqualTo(TaskStage.READY);
        assertThat(again.role()).isEqualTo(ValidationRole.RECORD);
        assertThat(stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(home.fleetSnapshot().snapshot().changing()).extracting(ChangingRequest::whyChanging)
                .containsExactly("its head is validated again; its validation is still at work in its Review and Verify stages");
        assertThatThrownBy(this::reportedDone).isInstanceOf(Refusal.class).hasMessageContaining("its pipeline run is still running");
        assertThat(home.inbox().allOf(LAMP)).extracting(InboxMessage::body).noneMatch(body -> body.contains("changing again"));
    }

    @Test
    void readsTheTaskReadyAgainOnlyOnceItsLatestValidationPassedAtThePublishedHead() throws IOException {
        projectValidatedBy("edi");
        validatedPublishedAndReady(committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp"));
        String polished = committed("brass.txt", "polished\n", "HRN-3 Polish the brass");
        Validation again = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();
        home.forge().pushed(BRANCH, polished);
        home.publishStage().publishTheValidatedHeads();
        home.forge().movesTheHeadOf(requestAddress(), polished);
        TaskStage whilePublished = stage();

        checksPassOn(requestAddress());
        reportedDone();

        assertThat(whilePublished).isEqualTo(TaskStage.CHANGING);
        assertThat(home.validations().get(again.id()).passedAt(polished)).isTrue();
        assertThat(home.deliveries().of(LAMP)).hasValueSatisfying(delivery -> assertThat(delivery.deliveredHead()).isEqualTo(polished));
        assertThat(stage()).isEqualTo(TaskStage.READY);
    }

    @Test
    void aShadowValidationMovesNoStageAndRefusesNoDone() throws IOException {
        projectValidatedBy("shadow");
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.home().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);
        MergeRequestView request = home.forge().opensADraft(home.registry().entryOf(HARNESS).requireForge(), BRANCH, new BaseBranch("main"), head);
        home.forge().pushed(BRANCH, head);
        reportedDone(request.address());

        Validation shadow = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        reportedDone(request.address());

        assertThat(shadow.role()).isEqualTo(ValidationRole.SHADOW);
        assertThat(home.validations().get(shadow.id()).isRunning()).isTrue();
        assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.ACCEPTED);
        assertThat(stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.deliveries().of(LAMP)).hasValueSatisfying(delivery -> assertThat(delivery.address()).isEqualTo(request.address()));
    }

    private void projectValidatedBy(String validation) throws IOException {
        WorkerFixtures.harnessOnTheForgeAt(home, forge.host(), "validation: " + validation, "quickChecks: ./mvnw -B -ntp test -Pfast")
                .queueingValidationsByHand();
        FixtureRepository.at(home.registry().entryOf(HARNESS).projectClone()).run("remote", "set-url", "--push", "origin", forge.url());
    }

    private void validatedPublishedAndReady(String head) throws IOException {
        Files.writeString(Files.createDirectories(home.home().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);
        home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();
        home.forge().pushed(BRANCH, head);
        home.publishStage().publishTheValidatedHeads();
        checksPassOn(requestAddress());
        reportedDone();
    }

    private String committed(String file, String content, String subject) throws IOException {
        return FixtureRepository.at(home.home().worktreeOf(HARNESS, LAMP)).write(file, content).commit(subject).head();
    }

    private void reviewedWithoutFindings() {
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.reportReview().report(reviewer.validation(), "{\"findings\": []}");
    }

    private void checksPassOn(MergeRequestAddress request) {
        home.forge().showsTheChecksOf(request, HeadChecks.PASSED);
        home.forge().showsTheMergeabilityOf(request, Mergeability.MERGEABLE);
        home.followMerges().watchTheOpenDrafts();
        home.checksStage().readThePublishedRequests();
    }

    private void reportedDone() {
        reportedDone(requestAddress());
    }

    private void reportedDone(MergeRequestAddress request) {
        home.inbox().unacknowledgedOf(LAMP).forEach(message -> home.workerInbox().acknowledge(worker.id(), message.number()));
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, request.url());
    }

    private MergeRequestAddress requestAddress() {
        return home.deliveries().of(LAMP).orElseThrow().address();
    }

    private TaskStage stage() {
        return home.tasks().get(LAMP).stage();
    }
}
