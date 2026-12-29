package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationRole;
import io.github.ythibos.edi.domain.worker.DoneCheck;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.StandInGitServer;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;
import io.github.ythibos.edi.web.worker.WorkerDetailText;

@Tag("adapter")
class ValidationOfRecordStagesTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskReference TASK = new TaskReference.ById(LAMP);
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
        assertThatThrownBy(this::reportedDone).isInstanceOf(Refusal.class).hasMessageContaining("its validation is still running");
        assertThat(home.inbox().allOf(LAMP)).extracting(InboxMessage::body).noneMatch(body -> body.contains("changing again"));
        assertThat(home.taskLinks().linksOf(List.of(home.tasks().get(LAMP))).get(LAMP).request().step()).isEqualTo("Review and Verify");
    }

    @Test
    void aDoneBeforeAnyValidationOfRecordIsHeldUntilEdiValidatePassesAndNamesNeitherThePipelineNorEdiDeliver() throws IOException {
        projectValidatedBy("edi");
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);

        assertThatThrownBy(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "https://github.com/example-owner/harness/pull/1"))
                .isInstanceOf(Refusal.class)
                .hasMessageContaining("no validation of record has passed yet: run `edi validate`")
                .hasMessageContaining("`edi validate` opens it as a draft once its validation passes")
                .hasMessageNotContaining("edi deliver")
                .hasMessageNotContaining("pipeline");
        assertThat(stage()).isEqualTo(TaskStage.WORKING);
    }

    @Test
    void aTaskDeliveredBeforeTheCutOverIsNotReadyForReviewUntilAValidationOfRecordPasses() throws IOException {
        projectValidatedBy("no-mistakes");
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);
        MergeRequestView request = home.forge().opensADraft(home.registry().entryOf(HARNESS).requireForge(), BRANCH, new BaseBranch("main"), head);
        home.forge().pushed(BRANCH, head);
        reportedDone(request.address());
        projectValidatedBy("edi");

        home.forge().marksReady(request.address());
        checksPassOn(request.address());

        assertThat(stage()).isEqualTo(TaskStage.DELIVERED);
    }

    @Test
    void aReadyTaskWhoseProjectMovesToEdiIsNoLongerReadyAndSaysNoValidationOfItsHeadHasPassed() throws IOException {
        projectValidatedBy("no-mistakes");
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);
        MergeRequestView request = home.forge().opensADraft(home.registry().entryOf(HARNESS).requireForge(), BRANCH, new BaseBranch("main"), head);
        home.forge().pushed(BRANCH, head);
        reportedDone(request.address());
        home.forge().marksReady(request.address());
        checksPassOn(request.address());
        TaskStage readyThroughNoMistakes = stage();
        projectValidatedBy("edi");

        home.followMerges().watchTheOpenDrafts();

        assertThat(readyThroughNoMistakes).isEqualTo(TaskStage.READY);
        assertThat(stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.events().stagesOf(LAMP)).last().extracting(StageReached::reason)
                .isEqualTo("its request is no longer ready: no validation of its head has passed yet");
    }

    @Test
    void beforeAnyValidationOfRecordTheTaskTheWorkerAndTheHandoverSayNoneHasRunYet() throws IOException {
        projectValidatedBy("edi");

        String handover = handedOver();

        assertThat(taskShown()).isEqualTo("No validation has run yet");
        assertThat(workerShown()).endsWith("\nNo validation has run yet.\n");
        assertThat(handover).contains("## The validation\n\nNo validation of the task has run yet.\n").doesNotContain("pipeline");
    }

    @Test
    void whileItsValidationOfRecordRunsTheSitrepTheTaskTheWorkerAndTheHandoverNameItAndItsStagesAtWork() throws IOException {
        projectValidatedBy("edi");
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Validation running = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        long number = running.id().value();

        assertThat(sitrep().atWork()).extracting(ConsoleSitrep.Ongoing::doing).containsExactly("validation Review and Verify");
        assertThat(taskShown()).isEqualTo("Validation " + number + " is still at work in its Review and Verify stages");
        assertThat(workerShown()).endsWith("\nValidation " + number + " is still at work in its Review and Verify stages.\n");
        assertThat(handedOver()).contains("## The validation\n\nThe latest validation, " + number + ", is still at work in its Review and Verify stages.\n");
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
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);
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
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);
        home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();
        home.forge().pushed(BRANCH, head);
        home.publishStage().publishTheValidatedHeads();
        checksPassOn(requestAddress());
        reportedDone();
    }

    private String committed(String file, String content, String subject) throws IOException {
        return FixtureRepository.at(home.workersRoot().copyOf(HARNESS, LAMP)).write(file, content).commit(subject).head();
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

    private ConsoleSitrep sitrep() {
        Instant now = home.clock().now();
        return PresenterFixtures.sitrepConsolePresenter().present(home.fleetSnapshot().snapshot(), now, ManualClock.UTC, "laptop", CaptainAddress.DEFAULT,
                Presence.presentSince(now), SpeechState.off(now), _ -> Map.of(), _ -> Map.of());
    }

    private String taskShown() {
        return home.taskDetail().detail(TASK).runOfRecord().inTheTaskDetail();
    }

    private String workerShown() {
        return new WorkerDetailText(PresenterFixtures.healthWords(), PresenterFixtures.moments()).text(home.workerDetail().detail(TASK));
    }

    private String handedOver() throws IOException {
        home.runtime().closeEveryWindow();
        home.runtime().leaveNoTranscriptOf(worker.session());
        home.relaunchWorker().relaunch(TASK, Actor.PRIMARY);
        return Files.readString(home.workersRoot().taskDirectory(LAMP).resolve("handover.md"));
    }
}
