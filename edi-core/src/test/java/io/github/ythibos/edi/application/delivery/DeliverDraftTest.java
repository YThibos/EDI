package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.application.delivery.DeliverDraft.DeliveredDraft;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.SyntheticSecrets;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class DeliverDraftTest {

    private static final TaskReference LAMP = TaskReference.parse("fit-lamp");

    @TempDir
    private Path directory;

    private TestHome home;
    private RegisteredForge forge;

    @BeforeAll
    static void requireGitleaks() {
        assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
    }

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        ProjectEntry harness = home.registry().entryOf(new ProjectName("harness"));
        forge = harness.requireForge();
        FixtureRepository.at(harness.projectClone()).run("remote", "set-url", "--push", "origin", DeliveryFixtures.PUSH_URL);
    }

    @Test
    void opensTheDraftTitledByTheKeyWithTheDeliveryNoteAsItsBody() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = pushed(dispatched);
        Files.writeString(home.workersRoot().taskDirectory(new TaskId("fit-lamp")).resolve("report.md"), "Fits the brass lamp in the hall.\n");
        home.forge().pushed(dispatched.launched().branch(), copy.head());

        DeliveredDraft delivered = home.deliverDraft().deliver(LAMP, Actor.PRIMARY);

        assertThat(delivered.opened()).isTrue();
        assertThat(delivered.delivery().draft()).isTrue();
        assertThat(home.forge().openedDrafts()).singleElement().satisfies(proposal -> {
            assertThat(proposal.title()).isEqualTo("HRN-3 Work on fit-lamp");
            assertThat(proposal.description()).isEqualTo("Fits the brass lamp in the hall.");
            assertThat(proposal.base()).isEqualTo(new BaseBranch("main"));
        });
        assertThat(home.deliveries().of(new TaskId("fit-lamp"))).contains(delivered.delivery());
        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("DraftOpened");
    }

    @Test
    void refusesToPostADescriptionThatCarriesWhatThePublishCheckRefusesAndNamesOnlyWhereItIs() throws IOException {
        home.writing("config/publish-denylist", "# synthetic deny-list\nacme-corp.example\n");
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = pushed(dispatched);
        home.forge().pushed(dispatched.launched().branch(), copy.head());
        Path report = home.workersRoot().taskDirectory(new TaskId("fit-lamp")).resolve("report.md");
        String token = SyntheticSecrets.githubToken();

        for (String carried : List.of("Built on build.acme-corp.example.", "The forge token is " + token + ".", "Ran it from /home/jdoe/projects/harness.",
                "The proxy at 10.20.30.40 answered.", "The proxy at proxy.internal:3128 answered.")) {
            Files.writeString(report, "Fits the brass lamp in the hall.\n" + carried + "\n");

            assertThatThrownBy(() -> home.deliverDraft().deliver(LAMP, Actor.PRIMARY)).as(carried).isInstanceOf(Refusal.class)
                    .hasMessageStartingWith("The publish check refuses the request's text: line 2 of the description")
                    .hasMessageContaining("rewrite it")
                    .satisfies(refusal -> assertThat(refusal.getMessage()).doesNotContain("acme-corp", token, "jdoe", "10.20.30.40", "proxy.internal"));
        }
        assertThat(home.forge().openedDrafts()).isEmpty();
        assertThat(home.deliveries().of(new TaskId("fit-lamp"))).isEmpty();
    }

    @Test
    void refusesToPostADescriptionThatCarriesASecretBehindAnOpeningGitleaksTakesForAPdfFile() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = pushed(dispatched);
        home.forge().pushed(dispatched.launched().branch(), copy.head());
        Files.writeString(home.workersRoot().taskDirectory(new TaskId("fit-lamp")).resolve("report.md"),
                "%PDF- is how the lamp's manual opens.\nThe forge token is " + SyntheticSecrets.githubToken() + ".\n");

        assertThatThrownBy(() -> home.deliverDraft().deliver(LAMP, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessageStartingWith("The publish check refuses the request's text: line 2 of the description: gitleaks rule github-pat;");
        assertThat(home.forge().openedDrafts()).isEmpty();
    }

    @Test
    void recordsTheDraftThePipelineAlreadyOpened() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = pushed(dispatched);
        home.forge().opensADraft(forge, dispatched.launched().branch(), new BaseBranch("main"), copy.head());

        DeliveredDraft delivered = home.deliverDraft().deliver(LAMP, Actor.PRIMARY);

        assertThat(delivered.opened()).isFalse();
        assertThat(home.forge().openedDrafts()).isEmpty();
        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("DraftRecorded");
    }

    @Test
    void refusesToRecordADraftThePipelineDescribedWithWhatThePublishCheckRefuses() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = pushed(dispatched);
        MergeRequestView opened = home.forge().opensADraft(forge, dispatched.launched().branch(), new BaseBranch("main"), copy.head());
        home.forge().describes(opened.address(), new RequestText("HRN-3 Fit the lamp", "Fits the lamp.\nThe proxy at proxy.internal:3128 answered.\n"));

        assertThatThrownBy(() -> home.deliverDraft().deliver(LAMP, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessage("The publish check refuses the request's text: line 2 of the description: a host and its port; rewrite it without what"
                        + " those places name, since a request's text is published as a commit is. A worker raises a refused place in the title or an"
                        + " acceptance criterion, which the task holds and not the delivery note, with edi status needs-decision.");
        assertThat(home.deliveries().of(new TaskId("fit-lamp"))).isEmpty();
    }

    @Test
    void refusesAShipsDoneWhileThePipelinesDescriptionCarriesWhatThePublishCheckRefuses() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        Worker worker = dispatched.launched().worker();
        MergeRequestView opened = WorkerFixtures.opensTheDraftOf(home, worker);
        home.forge().describes(opened.address(), new RequestText("HRN-3 Fit the lamp", "Fits the lamp.\nRan it from /home/jdoe/projects/harness.\n"));

        assertThatThrownBy(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.")).isInstanceOf(Refusal.class)
                .hasMessage("This done is accepted once its claims hold: the publish check refuses the text of " + opened.address()
                        + " (line 2 of the description: a home path), so rewrite your delivery note without what those places name and validate"
                        + " again with edi validate, or raise a refused place in the title or an acceptance criterion, which the task holds and not the"
                        + " delivery note, with edi status needs-decision.");
        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("DeliveryRefused");

        home.forge().describes(opened.address(), new RequestText("HRN-3 Fit the lamp", "Fits the lamp.\n"));
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");
        assertThat(home.deliveries().of(new TaskId("fit-lamp"))).isPresent();
    }

    @Test
    void recordsAMergeRequestAlreadyReadyForReview() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = pushed(dispatched);
        home.forge().opensAReadyMergeRequest(forge, dispatched.launched().branch(), new BaseBranch("main"), copy.head());

        DeliveredDraft delivered = home.deliverDraft().deliver(LAMP, Actor.PRIMARY);

        assertThat(delivered.opened()).isFalse();
        assertThat(delivered.delivery().draft()).isFalse();
        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("DraftRecorded");
    }

    @Test
    void refusesAMergeRequestNotAtTheCopysHeadOrAlreadyMerged() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        pushed(dispatched);
        MergeRequestView older = home.forge().opensADraft(forge, dispatched.launched().branch(), new BaseBranch("main"), "an-older-head");

        assertThatThrownBy(() -> home.deliverDraft().deliver(LAMP, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessageContaining("push the copy's head first");

        home.forge().merges(older.address(), "3333");
        assertThatThrownBy(() -> home.deliverDraft().deliver(LAMP, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessage(older.address() + " is merged already; edi merged fit-lamp follows its merge.");
        assertThat(home.deliveries().of(new TaskId("fit-lamp"))).isEmpty();
        assertThat(home.forge().openedDrafts()).isEmpty();
    }

    @Test
    void opensADraftToTheBaseOnceItsRequestMergedIntoAnotherBranch() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = pushed(dispatched);
        home.forge().pushed(dispatched.launched().branch(), copy.head());
        MergeRequestView stacked = home.forge().opensADraft(forge, dispatched.launched().branch(), new BaseBranch("main"), copy.head());
        home.forge().retargets(stacked.address(), "slice/lamps");
        home.forge().merges(stacked.address(), "3333");

        DeliveredDraft delivered = home.deliverDraft().deliver(LAMP, Actor.PRIMARY);

        assertThat(delivered.opened()).isTrue();
        assertThat(home.forge().openedDrafts()).singleElement().satisfies(proposal -> assertThat(proposal.base()).isEqualTo(new BaseBranch("main")));
        assertThat(delivered.delivery().address()).isNotEqualTo(stacked.address());
        assertThat(delivered.delivery().isOpen()).isTrue();
        assertThat(delivered.delivery().stackedOn()).isNull();
        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).endsWith("DraftOpened");
    }

    @Test
    void opensDraftsOnlyForShipsDeliveredForReview() throws IOException {
        DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3", DeliveryMode.LOCAL_BRANCH));

        assertThatThrownBy(() -> home.deliverDraft().deliver(LAMP, Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp is delivered local-branch; edi deliver opens drafts for ships delivered draft-review only.");
    }

    private static FixtureRepository pushed(DispatchOutcome dispatched) throws IOException {
        return DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
    }
}
