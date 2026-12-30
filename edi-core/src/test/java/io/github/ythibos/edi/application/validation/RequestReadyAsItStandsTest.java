package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.DraftProposal;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FakeForge;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.StandInGitServer;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
@Execution(ExecutionMode.CONCURRENT)
class RequestReadyAsItStandsTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final String QUICK_CHECKS = "./mvnw -B -ntp test -Pfast";
    private static final String NOTE = "The brass lamp hangs at the bow.\n";
    private static final String RELEASE_LABELS =
            "releaseLabels: { oneOf: ['release::patch', 'release::minor', 'release::major'], default: 'release::patch' }";
    private static final String NAMED_LABELS = "release::patch, release::minor, release::major";
    private static final Duration PAST_THE_LONGEST_WAIT = TestHome.LONGEST_WAIT_FOR_CHECKS.plusMinutes(1);
    private static final String WITHOUT_THE_HARNESS = """
            projects:
              - name: EDI
                tracker: { kind: edi, projectKey: EDI }
                forge: { kind: github, path: example-owner/EDI, account: example-owner }
                base: main
            """;

    @TempDir
    private Path directory;

    private TestHome home;
    private StandInGitServer server;
    private FakeForge forge;
    private Worker worker;

    @AfterEach
    void stopTheForgeAndTheQueue() {
        if (server != null) {
            server.close();
            home.validationQueue().close();
        }
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void readiesARequestWithItsLabelASingleKeyAndAPlainDescription(ForgeKind kind) throws IOException {
        dispatched(kind, "HRN-3: Fit the lamp", RELEASE_LABELS);

        Validation validation = published("brass\n", NOTE + "\nRelease label: release::minor\n");
        checksEndIn(HeadChecks.PASSED);
        reportedDone();

        DraftProposal opened = forge.openedDrafts().getFirst();
        assertThat(opened.title()).isEqualTo("HRN-3 Fit the lamp");
        assertThat(opened.releaseLabel()).contains("release::minor");
        assertThat(opened.description()).contains("- the project's quick checks: passed").doesNotContainPattern("(?i)\\bedi\\b")
                .doesNotContain("publish-check", validation.outgoing(), QUICK_CHECKS);
        assertThat(forge.labelsOf(request())).containsExactly("release::minor");
        assertThat(forge.markedReady()).containsExactly(request());
        assertThat(home.validations().get(validation.id()).outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.READY);
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void setsTheDefaultLabelWhereTheNoteNamesNone(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", RELEASE_LABELS);

        published("brass\n", NOTE);

        assertThat(forge.labelsOf(request())).containsExactly("release::patch");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void refusesALabelTheProjectDoesNotRegisterBeforeAnythingIsPosted(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", RELEASE_LABELS);

        Validation validation = publishing("brass\n", NOTE + "\nRelease label: release::huge\n");

        assertThat(home.validations().get(validation.id()).publish().findings()).singleElement().extracting(Finding::description).asString()
                .contains("release::huge", NAMED_LABELS);
        assertThat(forge.openedDrafts()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void neverReadiesARequestWithoutAReleaseLabelAndNamesTheLabelsItMisses(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", RELEASE_LABELS);
        Validation validation = published("brass\n", NOTE);
        forge.carries(request(), List.of("lamps"));

        checksEndIn(HeadChecks.PASSED);

        assertThat(theFindingThatFailed(validation)).contains("carries none of the labels " + NAMED_LABELS);
        assertThat(lastMessage()).contains("carries none of the labels " + NAMED_LABELS, "edi status done");
        assertThat(forge.markedReady()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void takesAReadyRequestBackOnceItsReleaseLabelIsRemoved(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", RELEASE_LABELS);
        published("brass\n", NOTE);
        checksEndIn(HeadChecks.PASSED);
        reportedDone();
        forge.carries(request(), List.of());

        home.followMerges().watchTheOpenDrafts();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.fleetSnapshot().snapshot().changing()).extracting(ChangingRequest::whyChanging)
                .containsExactly("without one of the labels " + NAMED_LABELS);
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void saysThatTheLabelIsNotCheckedWhileTheRegistryCannotBeRead(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", RELEASE_LABELS);
        published("brass\n", NOTE);
        checksEndIn(HeadChecks.PASSED);
        reportedDone();
        forge.carries(request(), List.of());
        home.followMerges().watchTheOpenDrafts();

        home.registering("projects: [ { name: harness");

        assertThat(home.fleetSnapshot().snapshot().changing()).extracting(ChangingRequest::whyChanging)
                .containsExactly("its release label not checked, since its project's registry entry cannot be read");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void readiesARequestWhosePipelineWasSkippedAtOnceWhereTheProjectCountsThatAsPassed(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", "skippedPipelinePasses: true");
        Validation validation = published("brass\n", NOTE);

        checksEndIn(HeadChecks.SKIPPED);

        assertThat(home.validations().get(validation.id()).outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(forge.markedReady()).containsExactly(request());
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void failsOnASkippedPipelineWhereTheProjectDoesNotCountItAsPassed(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        Validation validation = published("brass\n", NOTE);

        checksEndIn(HeadChecks.SKIPPED);

        assertThat(theFindingThatFailed(validation)).contains("was skipped at " + validation.head());
        assertThat(lastMessage()).contains("was skipped at " + validation.head());
        assertThat(forge.markedReady()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void endsItsWaitForChecksThatNeverFinishNamingThem(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        Validation validation = published("brass\n", NOTE);
        checksEndIn(HeadChecks.UNDECIDED);
        assertThat(home.validations().get(validation.id()).isReadingItsChecks()).as("within its longest wait").isTrue();

        home.clock().advance(PAST_THE_LONGEST_WAIT);
        deliveryRound();

        assertThat(theFindingThatFailed(validation)).contains("waited longer than 120 minutes for the checks of " + request());
        assertThat(lastMessage()).contains("waited longer than 120 minutes for the checks of " + request());
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void endsItsWaitForAForgeThatNeverSaysWhetherTheRequestMerges(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        Validation validation = published("brass\n", NOTE);
        forge.showsTheChecksOf(request(), HeadChecks.PASSED);

        home.clock().advance(PAST_THE_LONGEST_WAIT);
        deliveryRound();

        assertThat(theFindingThatFailed(validation)).contains("whether " + request() + " merges cleanly");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void endsItsWaitForAHeadTheForgeNeverShows(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        Validation validation = published("brass\n", NOTE);
        forge.movesTheHeadOf(request(), "9999999999999999999999999999999999999999");

        home.clock().advance(PAST_THE_LONGEST_WAIT);
        deliveryRound();

        assertThat(theFindingThatFailed(validation)).contains("to show the published head " + validation.head());
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void endsItsWaitForAConflictTheForgeKeepsShowingWithoutAMovedTarget(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        Validation validation = published("brass\n", NOTE);
        forge.showsTheMergeabilityOf(request(), Mergeability.CONFLICTING);

        home.clock().advance(PAST_THE_LONGEST_WAIT);
        deliveryRound();

        assertThat(theFindingThatFailed(validation)).contains("to settle its conflict with origin/main");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void endsItsWaitWhereEveryReadingFails(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        Validation validation = published("brass\n", NOTE);
        home.registering(WITHOUT_THE_HARNESS);
        home.checksStage().readThePublishedRequests();
        assertThat(home.validations().get(validation.id()).isReadingItsChecks()).as("within its longest wait").isTrue();

        home.clock().advance(PAST_THE_LONGEST_WAIT);
        home.checksStage().readThePublishedRequests();

        assertThat(theFindingThatFailed(validation)).contains("a reading that does not fail", "harness is not a registered project");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void keepsThePassOfARequestReadAfterTheLongestWaitWhoseNextViewFails(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        Validation validation = published("brass\n", NOTE);
        forge.showsTheChecksOf(request(), HeadChecks.PASSED);
        forge.showsTheMergeabilityOf(request(), Mergeability.MERGEABLE);
        forge.markReady(home.registry().entryOf(HARNESS).requireForge(), request());
        home.followMerges().watchTheOpenDrafts();
        forge.cannotShow(request());

        home.clock().advance(PAST_THE_LONGEST_WAIT);
        home.checksStage().readThePublishedRequests();

        assertThat(home.validations().get(validation.id()).outcome()).isEqualTo(ValidationOutcome.PASSED);
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void keepsTheTitleAndTheLabelAPersonChangedSinceTheLastPublish(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", RELEASE_LABELS);
        published("brass\n", NOTE);
        checksEndIn(HeadChecks.PASSED);
        forge.describes(request(), new RequestText("HRN-3 Hang the brass lamp", "Rewritten by hand."));
        forge.carries(request(), List.of("lamps", "release::major"));

        published("polished brass\n", NOTE);

        RequestText posted = forge.textOf(home.registry().entryOf(HARNESS).requireForge(), request());
        assertThat(posted.title()).isEqualTo("HRN-3 Hang the brass lamp");
        assertThat(posted.description()).as("the description is always composed again").startsWith("## Verification").doesNotContain("Rewritten");
        assertThat(forge.labelsOf(request())).containsExactly("lamps", "release::major");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void replacesTheLabelOnceTheNoteNamesAnotherAndKeepsTheLabelsThatAreNoReleaseLabel(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", RELEASE_LABELS);
        published("brass\n", NOTE);
        checksEndIn(HeadChecks.PASSED);
        forge.carries(request(), List.of("lamps", "release::patch"));

        published("polished brass\n", NOTE + "\nRelease label: release::minor\n");

        assertThat(forge.labelsOf(request())).containsExactly("lamps", "release::minor");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void setsTheLabelTheNoteNamesOnADraftOpenedWithAnotherBeforeAnyPublication(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp", RELEASE_LABELS);
        MergeRequestView open = forge.opensADraft(home.registry().entryOf(HARNESS).requireForge(), BRANCH, new BaseBranch("main"), "1111");
        forge.carries(open.address(), List.of("release::patch"));

        published("brass\n", NOTE + "\nRelease label: release::minor\n");

        assertThat(forge.labelsOf(open.address())).containsExactly("release::minor");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void leavesARequestADraftThatAPersonPutBackToDraft(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        published("brass\n", NOTE);
        checksEndIn(HeadChecks.PASSED);
        forge.putsBackToDraft(request());

        Validation again = published("polished brass\n", NOTE);
        checksEndIn(HeadChecks.PASSED);

        assertThat(home.validations().get(again.id()).outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(home.validations().get(again.id()).checks().findings()).singleElement().satisfies(finding -> {
            assertThat(finding.action()).isEqualTo(FindingAction.NOTE);
            assertThat(finding.description()).contains("was put back to draft");
        });
        assertThat(forge.markedReady()).as("marked once, by the first validation").hasSize(1);
        assertThat(home.deliveries().of(LAMP)).map(Delivery::draft).contains(true);
        assertThat(lastMessage()).contains("left its merge request a draft");
    }

    @ParameterizedTest
    @EnumSource(ForgeKind.class)
    void refusesADescriptionThatNamesACommandOfTheHarnessWhereTheDenyListHoldsItsName(ForgeKind kind) throws IOException {
        dispatched(kind, "Fit the lamp");
        home.writing("config/publish-denylist", "EDI\n");

        Validation validation = publishing("brass\n", "The medium lamp hangs at the bow.\nChecked with `edi validate`.\n");

        assertThat(home.validations().get(validation.id()).publish().findings()).singleElement().extracting(Finding::description).asString()
                .contains("line 11 of the description", "the name of the harness or one of its commands");
        assertThat(forge.openedDrafts()).isEmpty();
    }

    private void dispatched(ForgeKind kind, String title, String... settings) throws IOException {
        assumeTrue(StandInGitServer.canServe(), "git http-backend is not installed, so no forge can be stood in for a push");
        home = WorkerFixtures.homeWithProjects(directory);
        home.buildingWith(new RecordingProjectBuild(home.clock()));
        server = StandInGitServer.serving(directory.resolve("upstream/harness"), "example-owner/harness");
        forge = home.forge(kind);
        WorkerFixtures.harnessOnTheForgeAt(home, kind, server.host(), withTheQuickChecks(settings)).queueingValidationsByHand();
        FixtureRepository.at(home.registry().entryOf(HARNESS).projectClone()).run("remote", "set-url", "--push", "origin", server.url());
        Intake intake = new Intake(TaskKind.SHIP, title, List.of(HARNESS), WorkKey.parse("HRN-3"), null, List.of(), null, null);
        worker = WorkerFixtures.dispatched(home, Task.queued(LAMP, intake, "Fit the lamp.", TestHome.START));
    }

    private static String[] withTheQuickChecks(String... settings) {
        String[] all = new String[settings.length + 1];
        all[0] = "quickChecks: " + QUICK_CHECKS;
        System.arraycopy(settings, 0, all, 1, settings.length);
        return all;
    }

    private Validation published(String lamp, String note) throws IOException {
        Validation validation = publishing(lamp, note);
        assertThat(home.validations().get(validation.id()).publish().findings()).isEmpty();
        assertThat(home.validations().get(validation.id()).isReadingItsChecks()).isTrue();
        return validation;
    }

    private Validation publishing(String lamp, String note) throws IOException {
        String head = FixtureRepository.at(home.workersRoot().copyOf(HARNESS, LAMP)).write("lamp.txt", lamp).commit("HRN-3 Fit the lamp").head();
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"), note);
        Validation validation = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.reportReview().report(reviewer.validation(), "{\"findings\": []}");
        forge.pushed(BRANCH, head);
        home.deliveries().of(LAMP).ifPresent(open -> forge.movesTheHeadOf(open.address(), head));
        home.publishStage().publishTheValidatedHeads();
        return validation;
    }

    private void checksEndIn(HeadChecks checks) {
        forge.showsTheChecksOf(request(), checks);
        forge.showsTheMergeabilityOf(request(), Mergeability.MERGEABLE);
        deliveryRound();
    }

    private void deliveryRound() {
        home.followMerges().watchTheOpenDrafts();
        home.checksStage().readThePublishedRequests();
    }

    private void reportedDone() {
        home.inbox().unacknowledgedOf(LAMP).forEach(message -> home.workerInbox().acknowledge(worker.id(), message.number()));
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, request().url());
    }

    private String theFindingThatFailed(Validation validation) {
        Validation failed = home.validations().get(validation.id());
        assertThat(failed.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(failed.checks().state()).isEqualTo(StageState.FAILED);
        assertThat(failed.checks().findings()).hasSize(1);
        return failed.checks().findings().getFirst().description();
    }

    private String lastMessage() {
        return home.inbox().allOf(LAMP).stream().map(InboxMessage::body).toList().getLast();
    }

    private MergeRequestAddress request() {
        return home.deliveries().of(LAMP).orElseThrow().address();
    }
}
