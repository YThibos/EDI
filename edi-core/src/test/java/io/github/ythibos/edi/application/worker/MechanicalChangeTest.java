package io.github.ythibos.edi.application.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.DoneCheck;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class MechanicalChangeTest {

    private static final TaskId TASK = new TaskId("rename-lamp");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        home.storing(List.of(WorkerFixtures.queuedShip("rename-lamp", "harness", "HRN-6")));
    }

    @Test
    void refusesAMechanicalDispatchWithoutItsExactChangeOrOnAProtectedFile() {
        assertThatThrownBy(() -> dispatch("", List.of("src/Lamp.java"))).isInstanceOf(Refusal.class).hasMessageContaining("states its exact expected change");
        assertThatThrownBy(() -> dispatch("Rename Lamp to Lantern.", List.of())).isInstanceOf(Refusal.class).hasMessageContaining("names every file");
        assertThatThrownBy(() -> dispatch("Fix a typo.", List.of("docs/decisions/ports-and-architecture-rules.md")))
                .isInstanceOf(Refusal.class).hasMessageContaining("never edits a decision record");
        assertThatThrownBy(() -> dispatch("Fix a typo.", List.of("src/main/resources/db/migration/V2__workers.sql")))
                .isInstanceOf(Refusal.class).hasMessageContaining("never edits a migration");
        assertThatThrownBy(() -> dispatch("Fix a typo.", List.of("src/test/java/LampTest.java")))
                .isInstanceOf(Refusal.class).hasMessageContaining("a test or its expected values");
    }

    @Test
    void acceptsADoneThatTouchesOnlyTheNamedFilesAndPassesTheVerifyCommand() throws IOException {
        Worker worker = mechanicalWorkerThatChanged("src/Lamp.java");

        home.checkMechanicalChange().check(worker.id());

        assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.ACCEPTED);
        assertThat(home.eventTypesOf(TASK)).endsWith("StatusReported", "DraftRecorded", "MechanicalChangeAccepted", "StageChanged")
                .containsOnlyOnce("DraftRecorded");
        assertThat(home.tasks().get(TASK).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.runtime().launches()).hasSize(1);
    }

    @Test
    void asksTheCaptainAboutACriterionNotMetOnceTheMechanicalDoneIsAccepted() throws IOException {
        home.forge().holdsTheIssueKeyed(WorkKey.parse("HRN-6"), "## Acceptance criteria\n\n1. The class is renamed.\n2. Its callers follow.\n");
        Files.createDirectories(home.workersRoot().taskDirectory(TASK));
        Files.writeString(home.workersRoot().taskDirectory(TASK).resolve("report.md"),
                "## Acceptance criteria\n\n1. `LanternTest`\n2. Not met: a caller is outside the named files\n");
        Worker worker = mechanicalWorkerThatChanged("src/Lamp.java");
        assertThat(home.decisions().everyOneOfTask(TASK)).isEmpty();

        home.checkMechanicalChange().check(worker.id());

        assertThat(home.tasks().get(TASK).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.decisions().everyOneOfTask(TASK)).singleElement()
                .satisfies(decision -> assertThat(decision.card().context()).contains("Criterion 2, \"Its callers follow.\", is not met", "a caller is outside the named files"));
    }

    @Test
    void handsAChangeBeyondTheNamedFilesToAnImplementationWorker() throws IOException {
        Worker worker = mechanicalWorkerThatChanged("src/Lamp.java", "src/Horn.java");

        home.checkMechanicalChange().check(worker.id());

        Worker handedOver = home.workers().get(new WorkerId(TASK, 2)).orElseThrow();
        assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.REFUSED);
        assertThat(home.workers().get(worker.id()).orElseThrow().isRetired()).isTrue();
        assertThat(handedOver.category()).isEqualTo(CategoryId.IMPLEMENTATION);
        assertThat(handedOver.route().model()).isEqualTo(new ModelId("claude-sonnet-5-5"));
        assertThat(home.eventTypesOf(TASK)).containsSubsequence("MechanicalChangeRefused", "WorkerRetired", "TaskDispatched");
        assertThat(Files.readString(home.workersRoot().taskDirectory(TASK).resolve("brief.md")))
                .contains("A mechanical worker's done was refused: the change touches [src/Horn.java], which the brief did not name.");
    }

    @Test
    void handsAChangeWhoseVerifyFailsToAnImplementationWorker() throws IOException {
        home.registering("""
                projects:
                  - name: harness
                    validation: edi
                    tracker: { kind: edi, projectKey: HRN }
                    forge: { kind: github, path: example-owner/harness, account: example-owner }
                    base: main
                    verify: "echo the build broke; exit 1"
                """);
        Worker worker = mechanicalWorkerThatChanged("src/Lamp.java");

        home.checkMechanicalChange().check(worker.id());

        assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.REFUSED);
        assertThat(Files.readString(home.workersRoot().taskDirectory(TASK).resolve("mechanical-verify.log"))).contains("the build broke");
        assertThat(home.workers().get(new WorkerId(TASK, 2))).isPresent();
    }

    @Test
    void handsADoneWithoutTheNamedChangeToAnImplementationWorker() throws IOException {
        Worker worker = doneReportedBy(mechanicalDispatch());

        home.checkMechanicalChange().check(worker.id());

        assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.REFUSED);
        assertThat(home.workers().get(new WorkerId(TASK, 2)).orElseThrow().category()).isEqualTo(CategoryId.IMPLEMENTATION);
        assertThat(home.eventTypesOf(TASK)).containsSubsequence("MechanicalChangeRefused", "WorkerRetired", "TaskDispatched");
        assertThat(Files.readString(home.workersRoot().taskDirectory(TASK).resolve("brief.md")))
                .contains("A mechanical worker's done was refused: the change touches none of [src/Lamp.java], the files the brief named.");
    }

    @Test
    void handsADoneWhoseClaimsNoLongerHoldToAnImplementationWorkerBeforeItsBuild() throws IOException {
        Worker worker = mechanicalWorkerThatChanged("src/Lamp.java");
        home.steerWorker().steer(TaskReference.parse(TASK.value()), "Rename the horn as well.", null, Actor.PRIMARY);

        home.checkMechanicalChange().check(worker.id());

        assertThat(home.workers().get(worker.id()).orElseThrow().doneCheck()).isEqualTo(DoneCheck.REFUSED);
        assertThat(home.workers().get(new WorkerId(TASK, 2)).orElseThrow().category()).isEqualTo(CategoryId.IMPLEMENTATION);
        assertThat(home.eventTypesOf(TASK)).containsSubsequence("MechanicalChangeRefused", "WorkerRetired", "TaskDispatched");
        assertThat(Files.readString(home.workersRoot().taskDirectory(TASK).resolve("brief.md")))
                .contains("A mechanical worker's done was refused: its done's claims do not hold: message 1 waits unacknowledged.");
        assertThat(home.workersRoot().taskDirectory(TASK).resolve("mechanical-verify.log")).doesNotExist();
        assertThat(home.tasks().get(TASK).stage()).isEqualTo(TaskStage.WORKING);
    }

    @Test
    void startsTheImplementationWorkerALittleLaterWhenThePriorityCouldNotBeReadAtTheHandOver() throws IOException {
        Worker worker = mechanicalWorkerThatChanged("src/Lamp.java", "src/Horn.java");
        home.forge().listsNoIssues();
        home.checkMechanicalChange().check(worker.id());
        assertThat(home.workers().get(new WorkerId(TASK, 2))).isEmpty();

        home.forge().answersItsIssuesAgain();
        home.launchDeferredDispatches().launchWhereThereIsRoom();

        assertThat(home.workers().get(new WorkerId(TASK, 2)).orElseThrow().category()).isEqualTo(CategoryId.IMPLEMENTATION);
        assertThat(home.events().ofTask(TASK)).filteredOn(event -> event.type().equals("TaskDispatched")).last()
                .satisfies(event -> assertThat(event.text("because")).startsWith("the mechanical change of rename-lamp#1 was refused: the change touches"
                        + " [src/Horn.java], which the brief did not name; its first launch failed: The priority of rename-lamp's item could not be read"));
        assertThat(Files.readString(home.workersRoot().taskDirectory(TASK).resolve("brief.md")))
                .contains("A mechanical worker's done was refused: the change touches [src/Horn.java], which the brief did not name.");
    }

    @Test
    void wakesThePrimaryWhenTheHandOverStillCannotStartAndKeepsItForTheNextDispatch() throws IOException {
        Worker worker = mechanicalWorkerThatChanged("src/Lamp.java", "src/Horn.java");
        home.forge().listsNoIssues();
        home.checkMechanicalChange().check(worker.id());

        home.launchDeferredDispatches().launchWhereThereIsRoom();

        assertThat(home.wakes().unacknowledged()).map(QueuedWake::wake).filteredOn(wake -> wake.kind() == WakeKind.DEFERRED_LAUNCH_FAILED).singleElement()
                .satisfies(wake -> assertThat(wake.detail()).startsWith("The priority of rename-lamp's item could not be read").contains("Trying again is enough"));
        assertThat(home.dispatches().deferred()).isEmpty();
        assertThat(home.dispatches().of(TASK).orElseThrow().category()).isEqualTo(CategoryId.IMPLEMENTATION);
    }

    private Worker mechanicalWorkerThatChanged(String... files) throws IOException {
        DispatchOutcome dispatched = mechanicalDispatch();
        FixtureRepository worktree = FixtureRepository.at(dispatched.launched().worktree());
        for (String file : files) {
            worktree.write(file, "class Lantern {}\n");
        }
        worktree.commit("HRN-6 Rename Lamp to Lantern");
        return doneReportedBy(dispatched);
    }

    private DispatchOutcome mechanicalDispatch() {
        return dispatch("Rename Lamp to Lantern in src/Lamp.java.", List.of("src/Lamp.java"));
    }

    private Worker doneReportedBy(DispatchOutcome dispatched) throws IOException {
        WorkerFixtures.opensTheDraftOf(home, dispatched.launched().worker());
        Worker reported = home.recordStatus().report(dispatched.launched().worker().id(), StatusState.DONE, null, null, "Renamed.");
        assertThat(reported.doneCheck()).isEqualTo(DoneCheck.CHECKING);
        return reported;
    }

    private DispatchOutcome dispatch(String spec, List<String> files) {
        return home.dispatchTask().dispatch(TaskReference.parse(TASK.value()), new DispatchRequest(CategoryId.MECHANICAL, spec, files, null),
                CallingSession.UNNAMED, Actor.PRIMARY);
    }
}
