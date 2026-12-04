package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ScoutPromoted;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class RetireFinishedWorkTest {

    private static final TaskId CAVES = new TaskId("map-caves");
    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void retiresAPromotedScoutAndKeepsItsReport() throws IOException {
        DispatchOutcome dispatched = deliveredScout();
        home.events().record(new ScoutPromoted(CAVES, new TaskId("fit-lamp")), Actor.PRIMARY, home.clock().now());

        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(CAVES).state()).isEqualTo(TaskState.DONE);
        assertThat(dispatched.launched().worktree()).doesNotExist();
        assertThat(report()).isRegularFile();
        assertThat(home.events().stagesOf(CAVES)).extracting(StageReached::stage, StageReached::reason).endsWith(
                tuple(TaskStage.RETIRED, "retired on its own: its report is filed and the scout was promoted to a ship"));
        assertThat(home.eventTypesOf(CAVES)).endsWith("TaskCleanedUp", "TaskRetiredOnItsOwn");
    }

    @Test
    void retiresAScoutOnceTheCaptainsAnswerAuthorisedItsPromotion() throws IOException {
        deliveredScout();
        TaskReference caves = new TaskReference.ById(CAVES);
        home.raiseDecision().raise(caves, Cards.authorising("Ship the cave plan?", CaptainWordAct.PROMOTE), Actor.PRIMARY);

        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(CAVES).state()).isEqualTo(TaskState.IN_FLIGHT);

        choosesOptionA(caves);
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(CAVES).state()).isEqualTo(TaskState.DONE);
        assertThat(report()).isRegularFile();
        assertThat(home.events().stagesOf(CAVES)).extracting(StageReached::reason)
                .endsWith("retired on its own: its report is filed and the captain's answer authorised its promotion");
        assertThat(home.wakes().unacknowledged()).extracting(queued -> queued.wake().kind())
                .contains(WakeKind.RETIRED_OWING_ITS_PROMOTION).doesNotContain(WakeKind.RETIRED_ON_ITS_OWN);
    }

    @Test
    void retiresAScoutInAProjectDeliveredToTheCaptainsCheckoutWhoseCheckoutNeverHoldsItsBranch() throws IOException {
        deliversToTheCaptainsCheckout();
        deliveredScout();
        TaskReference caves = new TaskReference.ById(CAVES);
        home.raiseDecision().raise(caves, Cards.authorising("Ship the cave plan?", CaptainWordAct.PROMOTE), Actor.PRIMARY);

        choosesOptionA(caves);
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(CAVES).state()).isEqualTo(TaskState.DONE);
        assertThat(home.eventTypesOf(CAVES)).doesNotContain("CleanupRefused").endsWith("TaskCleanedUp", "TaskRetiredOnItsOwn");
    }

    @Test
    void keepsAScoutWhoseAnswerChoseToDigFurther() throws IOException {
        deliveredScout();
        TaskReference caves = new TaskReference.ById(CAVES);
        home.raiseDecision().raise(caves, Cards.card("Dig further into the east cave?"), Actor.PRIMARY);

        choosesOptionA(caves);
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(CAVES).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.eventTypesOf(CAVES)).doesNotContain("TaskRetiredOnItsOwn");
    }

    @Test
    void keepsAScoutWhoseAnswerChoseToDropIt() throws IOException {
        DispatchOutcome dispatched = deliveredScout();
        TaskReference caves = new TaskReference.ById(CAVES);
        home.raiseDecision().raise(caves, Cards.authorising("Drop the cave scout?", CaptainWordAct.DROP), Actor.PRIMARY);

        choosesOptionA(caves);
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(CAVES).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(dispatched.launched().worktree()).isDirectory();
        assertThat(home.eventTypesOf(CAVES)).doesNotContain("TaskRetiredOnItsOwn");
    }

    @Test
    void keepsAScoutWithAnOpenDecisionEvenOnceItIsPromoted() throws IOException {
        deliveredScout();
        home.raiseDecision().raise(new TaskReference.ById(CAVES), Cards.card("Which cave first?"), Actor.PRIMARY);
        home.events().record(new ScoutPromoted(CAVES, new TaskId("fit-lamp")), Actor.PRIMARY, home.clock().now());

        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(CAVES).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.eventTypesOf(CAVES)).doesNotContain("TaskRetiredOnItsOwn");
    }

    @Test
    void keepsAnUnpromotedScoutThatRaisedNoDecisionForTheCaptainToSeeItsReport() throws IOException {
        DispatchOutcome dispatched = deliveredScout();

        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(CAVES).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(dispatched.launched().worktree()).isDirectory();
        assertThat(home.eventTypesOf(CAVES)).doesNotContain("TaskRetiredOnItsOwn");
    }

    @Test
    void mentionsARetirementToThePrimaryOnce() throws IOException {
        deliveredScout();
        home.events().record(new ScoutPromoted(CAVES, new TaskId("fit-lamp")), Actor.PRIMARY, home.clock().now());

        home.retireFinishedWork().retire();
        home.retireFinishedWork().retire();

        assertThat(home.wakes().unacknowledged()).filteredOn(queued -> queued.wake().kind() == WakeKind.RETIRED_ON_ITS_OWN).hasSize(1)
                .allSatisfy(queued -> assertThat(queued.wake().detail()).isEqualTo("its report is filed and the scout was promoted to a ship"));
        assertThat(home.wakes().unacknowledged()).extracting(queued -> queued.wake().kind()).doesNotContain(WakeKind.RETIRED_OWING_ITS_PROMOTION);
    }

    @Test
    void retiresAShipDeliveredToTheCaptainsCheckoutOnceItsBranchLanded() throws IOException {
        DispatchOutcome dispatched = deliveredToTheCaptainsCheckout();
        FixtureRepository copy = FixtureRepository.at(dispatched.launched().worktree());
        FixtureRepository upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        upstream.commit("Fit the lamp, squashed");

        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.DONE);
        assertThat(copy.root()).doesNotExist();
        assertThat(home.events().stagesOf(LAMP)).extracting(StageReached::reason)
                .endsWith("retired on its own: its branch is delivered to the captain's checkout");
    }

    @Test
    void refusesToRetireADeliveredShipWhoseWorkHasNotLandedAndShowsWhat() throws IOException {
        DispatchOutcome dispatched = deliveredToTheCaptainsCheckout();
        FixtureRepository copy = FixtureRepository.at(dispatched.launched().worktree());

        home.retireFinishedWork().retire();
        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.IN_FLIGHT);
        assertThat(copy.root()).isDirectory();
        assertThat(home.eventTypesOf(LAMP)).containsOnlyOnce("CleanupRefused").doesNotContain("TaskRetiredOnItsOwn");
        assertThat(home.wakes().unacknowledged()).filteredOn(queued -> queued.wake().kind() == WakeKind.CLEANUP_REFUSED).hasSize(1)
                .allSatisfy(queued -> assertThat(queued.wake().detail()).contains("\"HRN-3 Fit the lamp\" is not in origin/main"));
    }

    @Test
    void leavesAShipDeliveredAsADraftToTheFollowOfItsMerge() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip(LAMP.value(), "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        DeliveryFixtures.deliveredAsADraft(home, dispatched);

        home.retireFinishedWork().retire();

        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.IN_FLIGHT);
        assertThat(home.eventTypesOf(LAMP)).doesNotContain("CleanupRefused", "TaskRetiredOnItsOwn");
    }

    private DispatchOutcome deliveredScout() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queued(CAVES.value(), TaskKind.SCOUT, "harness", "HRN-5"));
        Files.writeString(report(), "The caves run north.\n");
        home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "The caves are mapped.");
        return dispatched;
    }

    private DispatchOutcome deliveredToTheCaptainsCheckout() throws IOException {
        deliversToTheCaptainsCheckout();
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip(LAMP.value(), "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "The lamp is fitted.");
        return dispatched;
    }

    private void deliversToTheCaptainsCheckout() throws IOException {
        FixtureRepository checkout = FixtureRepository.at(home.home().root().resolve("projects/harness")).clonedInto(directory.resolve("checkouts/harness"));
        home.registering("""
                projects:
                  - name: harness
                    tracker: { kind: edi, projectKey: HRN }
                    base: main
                    delivery: local-branch
                    captainCheckout: %s
                """.formatted(checkout.root()));
    }

    private void choosesOptionA(TaskReference task) {
        home.answerDecision().answer(task, new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);
    }

    private Path report() {
        return home.home().taskDirectory(CAVES).resolve("report.md");
    }
}
