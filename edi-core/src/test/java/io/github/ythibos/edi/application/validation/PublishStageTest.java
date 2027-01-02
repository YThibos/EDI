package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.DraftProposal;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.ShadowValidation;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.worker.DoneCheck;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.StandInGitServer;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class PublishStageTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final String QUICK_CHECKS = "./mvnw -B -ntp test -Pfast";
    private static final String DELIVERY_NOTE = "The brass lamp hangs at the bow.\n";
    private static final String WITHOUT_THE_HARNESS = """
            projects:
              - name: EDI
                validation: edi
                tracker: { kind: edi, projectKey: EDI }
                forge: { kind: github, path: example-owner/EDI, account: example-owner }
                base: main
            """;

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
        projectOnTheStandInForge();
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
    void pushesTheValidatedHeadToItsBranchAndOpensADraftWhoseDescriptionListsEachVerifyCommandWithItsResult() throws IOException {
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"), DELIVERY_NOTE);
        Validation validation = validatedAndReviewed();
        home.forge().pushed(BRANCH, head);

        home.publishStage().publishTheValidatedHeads();

        Validation published = home.validations().get(validation.id());
        assertThat(published.outcome()).isEqualTo(ValidationOutcome.RUNNING);
        assertThat(published.publish().state()).isEqualTo(StageState.PASSED);
        assertThat(published.isReadingItsChecks()).isTrue();
        assertThat(upstreamBranchHead()).isEqualTo(head);
        assertThat(home.validations().publicationOf(validation.id())).map(Publication::publishedHead).contains(head);
        DraftProposal draft = home.forge().openedDrafts().getFirst();
        assertThat(home.forge().openedDrafts()).hasSize(1);
        assertThat(draft.title()).isEqualTo("HRN-3 Work on fit-lamp");
        assertThat(draft.description()).contains(
                "## Verification",
                "These checks ran on the head commit " + head + ":",
                "- the project's quick checks: passed in 3m 0s",
                "- the scan for secrets and private details: passed in 0s",
                "## Delivery note\n\nThe brass lamp hangs at the bow.")
                .doesNotContain("Captain's intent", "publish-check", validation.outgoing(), "Do the work on fit-lamp.", home.home().root().toString());
        assertThat(home.deliveries().of(LAMP)).hasValueSatisfying(delivery -> assertThat(delivery.headCommit()).isEqualTo(head));
        assertThat(home.eventTypesOf(LAMP)).containsSubsequence("StageFinished", "DraftOpened", "StageFinished").doesNotContain("ValidationPassed");
        assertThat(home.home().pinnedWorktreeOf(validation.id())).as("no stage left reads it").doesNotExist();
    }

    @Test
    void writesWhatTheDeliveryAddedBeyondTheItemWithoutItsDecisionsInTheDescriptionOfAnotherProject() throws IOException {
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"),
                DELIVERY_NOTE + "\n## Added beyond the item\n\n- D212: a dimmer on the hall switch\n");
        validatedAndReviewed();
        home.forge().pushed(BRANCH, head);

        home.publishStage().publishTheValidatedHeads();

        assertThat(home.forge().openedDrafts()).singleElement().extracting(DraftProposal::description).asString()
                .contains("## Added beyond the item\n\n- a dimmer on the hall switch").doesNotContain("D212");
    }

    @Test
    void refusesADescriptionOfAnotherProjectThatCarriesADecisionCodeBeforeAColonAndPublishesNothing() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"),
                DELIVERY_NOTE + "\nBrass, as settled in D103: the hall wants it.\n");
        Validation validation = validatedAndReviewed();

        home.publishStage().publishTheValidatedHeads();

        assertThat(home.validations().get(validation.id()).publish().findings()).singleElement()
                .satisfies(finding -> assertThat(finding.description()).startsWith("Publish was refused: ").contains("\"D103\" is an internal decision"));
        assertThat(home.forge().openedDrafts()).isEmpty();
    }

    @Test
    void refusesATitleOfTwoLinesBeforeAnythingIsPushed() throws IOException {
        TaskId mast = new TaskId("fit-mast");
        Worker rigger = WorkerFixtures.dispatched(home, Task.queued(mast, new Intake(TaskKind.SHIP, "Fit the mast\nand the sail", List.of(HARNESS),
                WorkKey.parse("HRN-4"), null, List.of(), null, null), "Fit the mast.", TestHome.START));
        FixtureRepository.at(home.workersRoot().copyOf(HARNESS, mast)).write("mast.txt", "oak\n").commit("HRN-4 Fit the mast");
        Validation validation = home.startValidation().validateTheCopyOf(mast, Actor.worker(rigger.id()));
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();

        home.publishStage().publishTheValidatedHeads();

        Validation failed = home.validations().get(validation.id());
        assertThat(failed.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(failed.publish().findings()).singleElement().satisfies(finding -> assertThat(finding.description())
                .startsWith("Publish could not run: A draft's title is one line that starts with its work key HRN-4"));
        assertThat(upstreamBranches()).doesNotContain("feature/HRN-4");
        assertThat(home.forge().openedDrafts()).isEmpty();
    }

    @Test
    void updatesTheTextOfTheRequestAlreadyOpenInsteadOfOpeningASecond() throws IOException {
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView open = home.forge().opensADraft(registeredForge(), BRANCH, new BaseBranch("main"), head);
        home.forge().describes(open.address(), new RequestText("HRN-3 Fit the lamp", "Written by hand."));
        validatedAndReviewed();

        home.publishStage().publishTheValidatedHeads();

        assertThat(home.forge().openedDrafts()).isEmpty();
        assertThat(home.forge().updatedTexts()).containsExactly(open.address());
        RequestText posted = home.forge().textOf(registeredForge(), open.address());
        assertThat(posted.title()).isEqualTo("HRN-3 Work on fit-lamp");
        assertThat(posted.description()).startsWith("## Verification").doesNotContain("Written by hand.");
        assertThat(home.eventTypesOf(LAMP)).contains("DraftRecorded").doesNotContain("DraftOpened");
    }

    @Test
    void validatesAPassedHeadAgainToReplaceADescriptionThePublishCheckRefuses() throws IOException {
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Validation passed = validatedAndReviewed();
        home.forge().pushed(BRANCH, head);
        home.publishStage().publishTheValidatedHeads();
        MergeRequestAddress request = home.deliveries().of(LAMP).orElseThrow().address();
        readyForReview(request);
        assertThat(home.validations().get(passed.id()).outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id())).id()).isEqualTo(passed.id());
        home.forge().describes(request, new RequestText("HRN-3 Work on fit-lamp", "Ran it from /home/jdoe/projects/harness."));

        Validation again = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        home.publishStage().publishTheValidatedHeads();

        assertThat(again.id()).isNotEqualTo(passed.id());
        assertThat(again.head()).isEqualTo(head);
        assertThat(home.forge().textOf(registeredForge(), request).description()).startsWith("## Verification").doesNotContain("jdoe");
    }

    @Test
    void refusesADescriptionThatCarriesAnAttributionLineNamingTheLineAndPublishesNothing() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("report.md"),
                DELIVERY_NOTE + "\nGenerated with an assistant\n");
        Validation validation = validatedAndReviewed();

        home.publishStage().publishTheValidatedHeads();

        Validation refused = home.validations().get(validation.id());
        assertThat(refused.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(refused.publish().findings()).singleElement().satisfies(finding -> {
            assertThat(finding.description()).startsWith("Publish was refused: ").contains("line 12 of the description");
            assertThat(finding.action()).isEqualTo(FindingAction.NOTE);
        });
        assertThat(upstreamBranches()).doesNotContain(BRANCH.toString());
        assertThat(home.forge().openedDrafts()).isEmpty();
        assertThat(home.validations().publicationOf(validation.id())).hasValueSatisfying(publication -> {
            assertThat(publication.head()).isEmpty();
            assertThat(publication.composed().description()).contains("Generated with an assistant");
        });
        assertThat(home.deliveries().of(LAMP)).isEmpty();
    }

    @Test
    void refusesThePublicationBeforeAnythingIsPushedWhileTheForgesToolIsLoggedInAsAnotherAccount() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Validation validation = validatedAndReviewed();
        home.forge().loggedInAs("someone-else");

        home.publishStage().publishTheValidatedHeads();

        Validation refused = home.validations().get(validation.id());
        assertThat(refused.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(refused.publish().findings()).singleElement().satisfies(finding -> assertThat(finding.description())
                .startsWith("Publish was refused: The forge's tool is logged in as someone-else"));
        assertThat(upstreamBranches()).doesNotContain(BRANCH.toString());
        assertThat(home.forge().openedDrafts()).isEmpty();
    }

    @Test
    void refusesThePublicationOfATaskWhoseProjectIsNoLongerRegisteredAndFinishesTheRound() throws IOException {
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Validation validation = validatedAndReviewed();
        home.registering(WITHOUT_THE_HARNESS);

        home.publishStage().publishTheValidatedHeads();

        Validation failed = home.validations().get(validation.id());
        assertThat(failed.outcome()).isEqualTo(ValidationOutcome.FAILED);
        assertThat(failed.publish().findings()).singleElement().satisfies(finding -> assertThat(finding.description())
                .isEqualTo("Publish was refused: harness is not a registered project; add it to the project registry first."));
        assertThat(upstreamBranches()).doesNotContain(BRANCH.toString());
        assertThat(home.forge().openedDrafts()).isEmpty();
    }

    @Test
    void passesAValidationOfATaskThatIsNotDeliveredAsADraftWithoutPublishingIt() throws IOException {
        WorkerFixtures.harnessOnTheForgeAt(home, forge.host(), "quickChecks: " + QUICK_CHECKS, "delivery: local-branch")
                .queueingValidationsByHand();
        committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Validation validation = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();

        home.publishStage().publishTheValidatedHeads();

        Validation passed = home.validations().get(validation.id());
        assertThat(passed.outcome()).isEqualTo(ValidationOutcome.PASSED);
        assertThat(passed.stage(StageName.PUBLISH)).isEmpty();
        assertThat(home.validations().publicationOf(validation.id())).isEmpty();
        assertThat(upstreamBranches()).doesNotContain(BRANCH.toString());
        assertThat(home.forge().openedDrafts()).isEmpty();
    }

    @Test
    void publishesNothingForAShadowValidationInTheStore() throws IOException {
        projectOnTheStandInForge();
        String head = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView open = home.forge().opensADraft(registeredForge(), BRANCH, new BaseBranch("main"), head);
        RequestText posted = new RequestText("HRN-3 Fit the lamp", "An earlier pipeline wrote this.");
        home.forge().describes(open.address(), posted);
        Validation validation = home.startValidation().validateTheCopyOf(LAMP, Actor.CORE);
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();
        home.leaveInShadow(validation);

        home.publishStage().publishTheValidatedHeads();

        assertThat(home.validations().inShadowOf(LAMP)).extracting(ShadowValidation::outcomeInWords).containsExactly("abandoned");
        assertThat(home.validations().publicationOf(validation.id())).isEmpty();
        assertThat(upstreamBranches()).doesNotContain(BRANCH.toString());
        assertThat(home.forge().openedDrafts()).isEmpty();
        assertThat(home.forge().updatedTexts()).isEmpty();
        assertThat(home.forge().textOf(registeredForge(), open.address())).isEqualTo(posted);
    }

    @Test
    void publishesNothingOfABaseThatIsGoneFromTheForgeUnjudged() throws IOException {
        FixtureRepository upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
        upstream.branch("feature/HRN-5").write("hull.txt", "oak from acme-corp.example\n").commit("HRN-5 Lay the hull").run("checkout", "--quiet", "main");
        Worker stacked = WorkerFixtures.dispatched(home, Task.queued(new TaskId("ring-bell"), new Intake(TaskKind.SHIP, "Ring the bell", List.of(HARNESS),
                WorkKey.parse("HRN-6"), new BaseBranch("feature/HRN-5"), List.of(), null, null), "Ring it.", TestHome.START));
        FixtureRepository.at(home.workersRoot().copyOf(HARNESS, stacked.id().task())).write("bell.txt", "bronze\n").commit("HRN-6 Ring the bell");
        Validation validation = home.startValidation().validateTheCopyOf(stacked.id().task(), Actor.worker(stacked.id()));
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();
        home.writing("config/publish-denylist", "acme-corp.example\n");
        upstream.run("branch", "-D", "feature/HRN-5");

        home.publishStage().publishTheValidatedHeads();

        assertThat(home.validations().get(validation.id()).publish().state()).isEqualTo(StageState.FAILED);
        assertThat(upstreamBranches()).containsExactly("main");
    }

    @Test
    void givesTheDoneThePublishedHeadAsItsDeliveredHead() throws IOException {
        String published = committed("lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        validatedAndReviewed();
        home.forge().pushed(BRANCH, published);
        home.publishStage().publishTheValidatedHeads();
        readyForReview(home.deliveries().of(LAMP).orElseThrow().address());
        String polished = committed("brass.txt", "polished\n", "HRN-3 Polish the brass");
        FixtureRepository.at(directory.resolve("upstream/harness")).run("fetch", "--quiet", copy().toString(), "HEAD:refs/heads/" + BRANCH);
        home.forge().movesTheHeadOf(home.deliveries().of(LAMP).orElseThrow().address(), polished);

        home.workerInbox().acknowledge(worker.id(), 1);
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, home.deliveries().of(LAMP).orElseThrow().address().url());

        assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.ACCEPTED);
        assertThat(home.deliveries().of(LAMP)).hasValueSatisfying(delivery -> assertThat(delivery.deliveredHead()).isEqualTo(published));
    }

    private void readyForReview(MergeRequestAddress request) {
        home.forge().showsTheChecksOf(request, HeadChecks.PASSED);
        home.forge().showsTheMergeabilityOf(request, Mergeability.MERGEABLE);
        home.followMerges().watchTheOpenDrafts();
        home.checksStage().readThePublishedRequests();
    }

    private void projectOnTheStandInForge() throws IOException {
        WorkerFixtures.harnessOnTheForgeAt(home, forge.host(), "quickChecks: " + QUICK_CHECKS).queueingValidationsByHand();
    }

    private String committed(String file, String content, String subject) throws IOException {
        return FixtureRepository.at(copy()).write(file, content).commit(subject).head();
    }

    private Path copy() {
        return home.workersRoot().copyOf(HARNESS, LAMP);
    }

    private Validation validatedAndReviewed() {
        Validation validation = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        reviewedWithoutFindings();
        assertThat(home.validations().get(validation.id()).isPublishing()).isTrue();
        return validation;
    }

    private void reviewedWithoutFindings() {
        Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.reportReview().report(reviewer.validation(), "{\"findings\": []}");
    }

    private RegisteredForge registeredForge() {
        return home.registry().entryOf(HARNESS).requireForge();
    }

    private String upstreamBranchHead() throws IOException {
        return FixtureRepository.at(directory.resolve("upstream/harness")).run("rev-parse", "refs/heads/" + BRANCH).strip();
    }

    private List<String> upstreamBranches() throws IOException {
        return FixtureRepository.at(directory.resolve("upstream/harness")).run("for-each-ref", "--format=%(refname:short)", "refs/heads/").lines().toList();
    }
}
