package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.TaskCost;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.FakeBoardHost;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.ValidationFixtures;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class CleanUpTaskTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private TestHome home;
    private FixtureRepository upstream;
    private FixtureRepository clone;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
        clone = FixtureRepository.at(home.home().root().resolve("projects/harness"));
    }

    @Test
    void waitsWhileTheWorkerStillWorks() {
        DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));

        assertThatThrownBy(() -> cleanUp("fit-lamp")).isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp#1 still works on fit-lamp;"
                        + " it is cleaned up once its done is accepted or the forge shows its merge request merged into the base branch,"
                        + " or once it is stopped with edi worker stop.");
    }

    @Test
    void takesAMergeTheForgeShowsAsTheHandOverOfAWorkerThatStillRuns() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        MergeRequestView merged = home.forge().merges(draft.address(), upstream.commit("Fit the lamp, squashed").head());
        home.deliveries().save(Delivery.of(LAMP, merged, new BaseBranch("main"), home.clock().now()));

        cleanUp("fit-lamp");

        assertThat(home.runtime().isRunning(dispatched.launched().worker().window())).isFalse();
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.DONE);
    }

    @Test
    void keepsACopyWhoseWorkerWroteWhileItsWindowClosedAndRecordsTheRefusal() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        MergeRequestView merged = home.forge().merges(draft.address(), upstream.commit("Fit the lamp, squashed").head());
        home.deliveries().save(Delivery.of(LAMP, merged, new BaseBranch("main"), home.clock().now()));
        home.runtime().whileTheNextWindowCloses(() -> written(copy, "late.txt"));

        assertThatThrownBy(() -> cleanUp("fit-lamp")).isInstanceOf(Refusal.class)
                .hasMessageStartingWith("fit-lamp is not cleaned up, because its work is not landed: ").hasMessageContaining("late.txt");

        assertThat(copy.root().resolve("late.txt")).hasContent("late");
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.IN_FLIGHT);
        assertThat(home.eventTypesOf(LAMP)).endsWith("CleanupRefused");
    }

    @Test
    void waitsForTheWorkerWhoseRequestMergedIntoAnotherBranchToStopBeforeRetiringTheLandedWork() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        MergeRequestView draft = WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        home.forge().retargets(draft.address(), "slice/lamps");
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        MergeRequestView mergedElsewhere = home.forge().merges(draft.address(), upstream.commit("Land slice/lamps, squashed").head());
        home.deliveries().save(Delivery.of(LAMP, mergedElsewhere, new BaseBranch("main"), home.clock().now()));

        assertThatThrownBy(() -> cleanUp("fit-lamp")).isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp#1 still works on fit-lamp;"
                        + " it is cleaned up once its done is accepted or the forge shows its merge request merged into the base branch,"
                        + " or once it is stopped with edi worker stop.");
        assertThat(home.runtime().isRunning(dispatched.launched().worker().window())).isTrue();
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.IN_FLIGHT);

        home.runtime().close(dispatched.launched().worker().window());
        cleanUp("fit-lamp");

        assertThat(copy.root()).doesNotExist();
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.DONE);
    }

    @Test
    void refusesUnlandedWorkAndLeavesEverythingAsItWas() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        DeliveryFixtures.deliveredAsADraft(home, dispatched);

        assertThatThrownBy(() -> cleanUp("fit-lamp")).isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp is not cleaned up, because its work is not landed: commit " + copy.head().substring(0, 12)
                        + " the worker's words: \"HRN-3 Fit the lamp\" is not in origin/main. Nothing is discarded without the captain's word.");
        assertThat(copy.root()).isDirectory();
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.IN_FLIGHT);
        assertThat(home.eventTypesOf(LAMP)).endsWith("CleanupRefused");
    }

    @Test
    void retiresTheCopyTheBranchAndTheWorkersOfLandedWorkAndCountsItsCost() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        Worker worker = dispatched.launched().worker();
        home.workerHooks().sessionStarted(worker.id(), worker.session(), directory.resolve("transcript.jsonl").toString());
        home.runtime().transcriptSpent(new TokenUsage(10, 200, 30, 4));
        ValidationFixtures.reviewedOfRecordSpending(home, LAMP, new TokenUsage(1, 2, 3, 4));
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        DeliveryFixtures.deliveredAsADraft(home, dispatched);
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        upstream.commit("Fit the lamp, squashed");
        String head = copy.head();

        cleanUp("fit-lamp");

        assertThat(copy.root()).doesNotExist();
        assertThat(clone.run("branch", "--list", "feature/HRN-3")).isBlank();
        assertThat(home.home().workerState(worker.id())).doesNotExist();
        assertThat(home.workers().get(worker.id()).orElseThrow().isRetired()).isTrue();
        assertThat(home.tasks().get(LAMP).state()).isEqualTo(TaskState.DONE);
        assertThat(home.taskCosts().of(LAMP)).hasValueSatisfying(cost -> {
            assertThat(cost.route()).isEqualTo(worker.route());
            assertThat(cost.workers()).isEqualTo(new TokenUsage(10, 200, 30, 4));
            assertThat(cost.pipelineIfKnown()).contains(new TokenUsage(1, 2, 3, 4));
        });
        assertThat(home.eventTypesOf(LAMP)).endsWith("WorkerRetired", "StageChanged", "StageChanged", "StageChanged", "TaskCostRecorded", "ReviewCounted",
                "TaskCleanedUp");
        assertThat(home.jdbc().sql("select json_extract(payload, '$.model') || ' at ' || json_extract(payload, '$.effort') from event where type = 'TaskCostRecorded'")
                .query(String.class).single()).isEqualTo("claude-sonnet-5-5 at high");
        assertThat(home.events().stagesOf(LAMP)).extracting(StageReached::stage, StageReached::reason).endsWith(
                tuple(TaskStage.MERGED, "merged at " + head),
                tuple(TaskStage.LANDED, "every commit up to the merged head is in the base"),
                tuple(TaskStage.RETIRED, "cleaned up"));
    }

    @Test
    void stopsEveryOtherTaskWaitingForTheTaskItCleansUp() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        home.addTask().add(Intakes.shipBlockedBy("paint-lamp", "Paint the lamp", "fit-lamp"), Actor.PRIMARY);
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        DeliveryFixtures.deliveredAsADraft(home, dispatched);
        upstream.run("fetch", "--quiet", copy.root().toString(), "HEAD");
        upstream.run("merge", "--quiet", "--squash", "FETCH_HEAD");
        upstream.commit("Fit the lamp, squashed");

        cleanUp("fit-lamp");

        assertThat(home.tasks().get(new TaskId("paint-lamp")).intake().blockedBy()).isEmpty();
    }

    @Test
    void refusesACopyThatHoldsANestedRepository() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        DeliveryFixtures.deliveredAsADraft(home, dispatched);
        FixtureRepository.initialise(Files.createDirectories(dispatched.launched().worktree().resolve("vendor/tool"))).write("a.txt", "a\n").commit("Start");

        assertThatThrownBy(() -> cleanUp("fit-lamp")).isInstanceOf(Refusal.class)
                .hasMessageContaining("vendor/tool/ is a repository nested in the copy, and nothing of it is landed");
    }

    @Test
    void cleansUpAScoutOnlyOnceItsReportExistsAndRemovesItsNestedRepositories() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queued("map-caves", TaskKind.SCOUT, "harness", "HRN-5"));
        Worker scout = dispatched.launched().worker();
        Path nested = Files.createDirectories(dispatched.launched().worktree().resolve("scratch/upstream-copy"));
        FixtureRepository.initialise(nested).write("a.txt", "a\n").commit("Start");
        Path report = Files.writeString(home.workersRoot().taskDirectory(new TaskId("map-caves")).resolve("report.md"), "The caves run north.\n");
        home.recordStatus().report(scout.id(), StatusState.DONE, null, null, "The caves are mapped.");
        Files.delete(report);

        assertThatThrownBy(() -> cleanUp("map-caves")).isInstanceOf(Refusal.class)
                .hasMessageContaining("a scout is cleaned up only after its done was accepted and its report");

        Files.writeString(report, "The caves run north.\n");
        cleanUp("map-caves");

        assertThat(dispatched.launched().worktree()).doesNotExist();
        assertThat(home.tasks().get(new TaskId("map-caves")).state()).isEqualTo(TaskState.DONE);
        assertThat(home.events().stagesOf(new TaskId("map-caves"))).extracting(StageReached::stage)
                .containsExactly(TaskStage.WORKING, TaskStage.DELIVERED, TaskStage.RETIRED);
        assertThat(home.taskCosts().of(new TaskId("map-caves"))).map(TaskCost::workers).contains(TokenUsage.NONE);
    }

    @Test
    void cleansUpAScoutWithoutCommitsInAProjectDeliveredToTheCaptainsCheckout() throws IOException {
        deliversToTheCaptainsCheckout();
        DispatchOutcome dispatched = deliveredScout();

        cleanUp("map-caves");

        assertThat(dispatched.launched().worktree()).doesNotExist();
        assertThat(home.tasks().get(new TaskId("map-caves")).state()).isEqualTo(TaskState.DONE);
    }

    @Test
    void refusesAScoutWhoseCommitIsNotLandedInAProjectDeliveredToTheCaptainsCheckout() throws IOException {
        deliversToTheCaptainsCheckout();
        DispatchOutcome dispatched = deliveredScout();
        FixtureRepository copy = DeliveryFixtures.committedIn(dispatched, "caves.md", "north\n", "HRN-5 Sketch the caves");
        String branch = dispatched.launched().branch().toString();

        assertThatThrownBy(() -> cleanUp("map-caves")).isInstanceOf(Refusal.class)
                .hasMessageContaining("commit " + copy.head().substring(0, 12) + " the worker's words: \"HRN-5 Sketch the caves\" is not in origin/main")
                .hasMessageNotContaining("captain's checkout");
        assertThat(copy.root()).isDirectory();
        assertThat(clone.run("rev-parse", "refs/edi/copies/map-caves/heads/" + branch).strip()).isEqualTo(copy.head());
        assertThat(home.tasks().get(new TaskId("map-caves")).state()).isNotEqualTo(TaskState.DONE);
    }

    @Test
    void refusesToCleanUpAScoutWhoseWorkerWorksAgainAfterItsDone() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queued("map-caves", TaskKind.SCOUT, "harness", "HRN-5"));
        Worker scout = dispatched.launched().worker();
        Files.writeString(home.workersRoot().taskDirectory(new TaskId("map-caves")).resolve("report.md"), "The caves run north.\n");
        home.recordStatus().report(scout.id(), StatusState.DONE, null, null, "The caves are mapped.");
        home.recordStatus().report(scout.id(), StatusState.WORKING, null, null, "Mapping the east cave too.");
        home.runtime().close(scout.window());

        assertThatThrownBy(() -> cleanUp("map-caves")).isInstanceOf(Refusal.class)
                .hasMessageContaining("a scout is cleaned up only after its done was accepted and its report");
        assertThat(home.tasks().get(new TaskId("map-caves")).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(dispatched.launched().worktree()).isDirectory();
    }

    @Test
    void retiresTheResearchBoardOfACleanedUpScoutAndStopsItsListener() throws IOException, InterruptedException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queued("map-caves", TaskKind.SCOUT, "harness", "HRN-5"));
        Worker scout = dispatched.launched().worker();
        Path taskDirectory = home.workersRoot().taskDirectory(new TaskId("map-caves"));
        Path board = Files.writeString(Files.createDirectories(taskDirectory).resolve("board.html"), "<!doctype html>\n");
        home.boardHost().holdsTheNextPollOpen();
        CountDownLatch polled = home.boardHost().expectPolls(1);
        home.armBoard().arm(scout.id(), TaskReference.parse("map-caves"), board, BoardRounds.binding());
        FakeBoardHost.await(polled);
        Files.writeString(taskDirectory.resolve("report.md"), "The caves run north.\n");
        home.recordStatus().report(scout.id(), StatusState.DONE, null, null, "The caves are mapped.");

        cleanUp("map-caves");

        home.boardHost().awaitStopOfTheHeldPoll();
        assertThat(home.boards().listening()).isEmpty();
        assertThat(home.eventTypesOf(new TaskId("map-caves"))).contains("BoardRetired");
    }

    private static void written(FixtureRepository copy, String file) {
        try {
            copy.write(file, "late\n");
        } catch (IOException unwritten) {
            throw new UncheckedIOException(unwritten);
        }
    }

    private void cleanUp(String task) {
        home.cleanUpTask().cleanUp(TaskReference.parse(task), Actor.PRIMARY);
    }

    private void deliversToTheCaptainsCheckout() throws IOException {
        FixtureRepository checkout = clone.clonedInto(directory.resolve("checkouts/harness"));
        home.registering("""
                projects:
                  - name: harness
                    validation: edi
                    tracker: { kind: edi, projectKey: HRN }
                    base: main
                    delivery: local-branch
                    captainCheckout: %s
                """.formatted(checkout.root()));
    }

    private DispatchOutcome deliveredScout() throws IOException {
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queued("map-caves", TaskKind.SCOUT, "harness", "HRN-5"));
        Files.writeString(home.workersRoot().taskDirectory(new TaskId("map-caves")).resolve("report.md"), "The caves run north.\n");
        home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "The caves are mapped.");
        return dispatched;
    }
}
