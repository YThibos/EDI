package io.github.ythibos.edi.application.dispatch;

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

import io.github.ythibos.edi.application.port.WorkerRuntime.Launch;
import io.github.ythibos.edi.application.port.WorkerRuntime.Login;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CaptainOverride;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.plan.PlanDraft;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.SliceDraft;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskSize;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.ExampleHome;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class DispatchTaskTest {

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHomeWithProjects() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void launchesAWorkerThatHoldsNoForgeLoginAndReadsTheForgeAsEdiLastFetchedIt() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        FixtureRepository.at(home.registry().entryOf(new ProjectName("harness")).projectClone())
                .configure("credential.https://github.com.helper", "!answer-a-token");

        DispatchOutcome outcome = dispatch("fit-lamp", "implementation");

        String noLogins = home.home().workerState(outcome.launched().worker().id()).resolve("no-forge-logins").toString();
        assertThat(home.runtime().lastLaunch().environment()).containsEntry("GH_CONFIG_DIR", noLogins).containsEntry("GLAB_CONFIG_DIR", noLogins)
                .containsEntry("GIT_TERMINAL_PROMPT", "0");
        FixtureRepository copy = FixtureRepository.at(outcome.launched().worktree());
        assertThat(copy.run("config", "--local", "--list").lines().filter(setting -> setting.startsWith("credential."))).containsExactly("credential.helper=");
        assertThat(copy.run("remote", "get-url", "origin").strip()).isEqualTo(home.workersRoot().objectsOf(new ProjectName("harness")).toString());
        assertThat(copy.run("remote", "get-url", "--push", "origin").strip()).isEqualTo("https://github.com/example-owner/harness");
        copy.run("fetch", "--quiet", "origin");
    }

    @Test
    void launchesAWorkerInATaskAddressedCopyOnAKeyedBranchFromTheOriginBase() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));

        DispatchOutcome outcome = dispatch("fit-lamp", "implementation");

        Path worktree = home.workersRoot().copies().resolve("harness/fit-lamp");
        Launch launch = home.runtime().lastLaunch();
        assertThat(outcome.wasDeferred()).isFalse();
        assertThat(outcome.launched().worktree()).isEqualTo(worktree);
        assertThat(outcome.launched().branch()).hasToString("feature/HRN-3");
        assertThat(home.git().currentBranch(worktree)).isEqualTo("feature/HRN-3");
        assertThat(launch.worktree()).isEqualTo(worktree);
        assertThat(launch.route()).isEqualTo(new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH));
        assertThat(launch.environment()).containsEntry("EDI_ROLE", "worker").containsEntry("EDI_TASK_ID", "fit-lamp");
        assertThat(launch.firstPrompt()).startsWith("\u2063EDI_OP: brief waiting: read ").endsWith("workers/tasks/fit-lamp/brief.md and follow it");
        assertThat(Files.readString(home.home().root().resolve("data/tasks/fit-lamp/brief.md"))).contains("# Brief: fit-lamp", "feature/HRN-3");
        assertThat(home.tasks().get(new TaskId("fit-lamp")).state()).isEqualTo(TaskState.IN_FLIGHT);
        assertThat(home.eventTypesOf(new TaskId("fit-lamp"))).containsExactly("TaskDispatched", "StageChanged");
    }

    @Test
    void givesAWorkerTheBrowserFetchedOnThisMachineInASessionOfItsOwn() throws IOException {
        Path browser = StandInScripts.installed(home.browserCaches().resolve("ms-playwright/chromium-1228/chrome-linux64/chrome"), "#!/bin/sh\n");
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));

        dispatch("fit-lamp", "implementation");

        assertThat(home.runtime().lastLaunch().environment()).containsEntry("EDI_BROWSER", browser.toString())
                .containsEntry("CHROME_DEVTOOLS_AXI_EXECUTABLE_PATH", browser.toString()).containsEntry("CHROME_DEVTOOLS_AXI_SESSION", "fit-lamp");
    }

    @Test
    void launchesAWorkerWithoutABrowserWhereNoneIsFound() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));

        dispatch("fit-lamp", "implementation");

        assertThat(home.runtime().lastLaunch().environment()).containsEntry("EDI_TASK_ID", "fit-lamp").doesNotContainKey("EDI_BROWSER");
    }

    @Test
    void refusesTheFirstDispatchOfATaskWhoseTitleCarriesInternalVocabularyUntilItIsRetitled() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3").retitled("Fit the lamp the captain chose")));

        assertThatThrownBy(() -> dispatch("fit-lamp", "implementation"))
                .isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp's title becomes the comment of the worklogs booked on its ticket, and in it"
                        + " \"captain\" is internal vocabulary; write \"developer\" instead; give it a plain title with edi task title fit-lamp \"<title>\""
                        + " and dispatch it again.");
        assertThat(home.runtime().launches()).isEmpty();

        home.retitleTask().retitle(TaskReference.parse("fit-lamp"), "Fit the lamp the developer chose", Actor.PRIMARY);

        assertThat(dispatch("fit-lamp", "implementation").wasDeferred()).isFalse();
    }

    @Test
    void runsASmallEdiTaskOnSonnetAndALargeOneOnOpusAndSaysWhichRuleChoseEach() throws IOException {
        home.storingWithTheirItemsRead(List.of(WorkerFixtures.sizedShip("fit-horn", "EDI", "EDI-9", TaskSize.S), WorkerFixtures.sizedShip("fit-bell", "EDI", "EDI-10", TaskSize.L),
                WorkerFixtures.queuedShip("fit-gong", "EDI", "EDI-11")));

        DispatchOutcome small = dispatch("fit-horn", "implementation");
        Route smallRoute = home.runtime().lastLaunch().route();
        DispatchOutcome large = dispatch("fit-bell", "implementation");
        Route largeRoute = home.runtime().lastLaunch().route();
        DispatchOutcome unsized = dispatch("fit-gong", "bugfix");

        assertThat(smallRoute).isEqualTo(new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH));
        assertThat(small.launched().route()).hasToString("claude-sonnet-5-5 at high, chosen by the override for EDI on implementation of size S");
        assertThat(Files.readString(home.home().root().resolve("data/tasks/fit-horn/brief.md")))
                .contains("- Model: claude-sonnet-5-5 at high, chosen by the override for EDI on implementation of size S\n");
        assertThat(largeRoute).isEqualTo(new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH));
        assertThat(large.launched().route().choice()).isEqualTo("chosen by the override for EDI on implementation");
        assertThat(home.runtime().lastLaunch().route()).isEqualTo(new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH));
        assertThat(unsized.launched().route().choice()).isEqualTo("chosen by the override for EDI on bugfix");
    }

    @Test
    void runsTheCaptainsOverrideAboveARuleThatNamesTheTasksSize() throws IOException {
        home.storing(List.of(WorkerFixtures.sizedShip("fit-horn", "EDI", "EDI-9", TaskSize.XS)));
        CaptainOverride captains = new CaptainOverride(new Route(new ModelId("claude-opus-5-5"), EffortLevel.MEDIUM), "the horn is subtle");

        String brief = home.dispatchTask().previewBrief(TaskReference.parse("fit-horn"),
                new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), captains), CallingSession.UNNAMED);
        DispatchOutcome outcome = home.dispatchTask().dispatch(TaskReference.parse("fit-horn"),
                new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), captains), CallingSession.UNNAMED, Actor.PRIMARY);

        assertThat(brief).contains("- Model: claude-opus-5-5 at medium, chosen by the captain's override: the horn is subtle\n");
        assertThat(home.runtime().lastLaunch().route()).isEqualTo(captains.route());
        assertThat(outcome.launched().route().choice()).isEqualTo("chosen by the captain's override: the horn is subtle");
    }

    @Test
    void briefsEdiValidateAndWritesTheIntentTheValidationIsJudgedAgainst() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));

        dispatch("fit-lamp", "implementation");

        assertThat(Files.readString(home.home().root().resolve("data/tasks/fit-lamp/brief.md"))).contains("```sh\nedi validate\n```");
        assertThat(home.home().root().resolve("data/tasks/fit-lamp/intent.md")).as("the intent the validation is judged against").isRegularFile();
    }

    @Test
    void sendsAScoutToAResearchBranch() throws IOException {
        home.storing(List.of(WorkerFixtures.queued("map-caves", TaskKind.SCOUT, "harness", "HRN-4")));

        assertThat(dispatch("map-caves", "research").launched().branch()).hasToString("research/HRN-4");
    }

    @Test
    void givesEachTaskOnTheSameKeyItsOwnBranch() throws IOException {
        home.storing(List.of(
                WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"),
                WorkerFixtures.queuedShip("fit-horn", "harness", "HRN-3"),
                WorkerFixtures.queuedShip("fit-bell", "harness", "HRN-3"),
                WorkerFixtures.queued("map-caves", TaskKind.SCOUT, "harness", "HRN-3")));

        dispatch("fit-lamp", "implementation");
        DispatchOutcome horn = dispatch("fit-horn", "implementation");
        DispatchOutcome bell = dispatch("fit-bell", "implementation");

        assertThat(horn.launched().branch()).hasToString("feature/HRN-3-1");
        assertThat(home.git().currentBranch(horn.launched().worktree())).isEqualTo("feature/HRN-3-1");
        assertThat(bell.launched().branch()).hasToString("feature/HRN-3-2");
        assertThat(dispatch("map-caves", "research").launched().branch()).hasToString("research/HRN-3");
    }

    @Test
    void keepsTheBranchOfALaunchThatFailedForItsOwnTask() throws IOException {
        home.storing(List.of(
                WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"),
                WorkerFixtures.queuedShip("fit-horn", "harness", "HRN-3")));
        home.runtime().duringTheNextLaunch(() -> {
            throw new IllegalStateException("The terminal multiplexer is gone.");
        });
        assertThatThrownBy(() -> dispatch("fit-lamp", "implementation")).hasMessageContaining("multiplexer is gone");

        DispatchOutcome horn = dispatch("fit-horn", "implementation");

        assertThat(horn.launched().branch()).hasToString("feature/HRN-3-1");
        assertThat(home.git().currentBranch(horn.launched().worktree())).isEqualTo("feature/HRN-3-1");
        assertThat(dispatch("fit-lamp", "implementation").launched().branch()).hasToString("feature/HRN-3");
    }

    @Test
    void refusesASecondWorkerWhileTheFirstIsLiveAndRelaunchesOnceItsWindowCloses() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        dispatch("fit-lamp", "implementation");

        assertThatThrownBy(() -> dispatch("fit-lamp", null)).isInstanceOf(Refusal.class).hasMessageContaining("already has a live worker, fit-lamp#1");

        home.runtime().closeEveryWindow();
        Worker second = dispatch("fit-lamp", null).launched().worker();

        assertThat(second.id()).isEqualTo(new WorkerId(new TaskId("fit-lamp"), 2));
        assertThat(home.workers().get(new WorkerId(new TaskId("fit-lamp"), 1)).orElseThrow().isRetired()).isTrue();
        assertThat(home.runtime().lastLaunch().worktree()).isEqualTo(home.workersRoot().copies().resolve("harness/fit-lamp"));
    }

    @Test
    void refusesASliceUntilTheSliceItWaitsForIsMergedAndThenLaunchesIt() throws IOException {
        home.addPlan().add(new PlanDraft(new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"),
                "docs/research/HRN-40-plan.md", PlanGo.named("D44"), 1, null), List.of(
                        new SliceDraft(1, "Fit the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-41"), "", null),
                        new SliceDraft(2, "Paint the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-42"), "", null))), Actor.PRIMARY);

        assertThatThrownBy(() -> dispatch("paint-the-lamp", "implementation")).isInstanceOf(Refusal.class)
                .hasMessage("paint-the-lamp waits for fit-the-lamp to be merged; it is dispatched once each wait is met.");
        home.putAt(new TaskId("fit-the-lamp"), TaskStage.MERGED);
        assertThat(dispatch("paint-the-lamp", "implementation").launched().branch()).hasToString("feature/HRN-42");
    }

    @Test
    void refusesWorkThatCannotGetAWorker() throws IOException {
        home.storing(List.of(
                WorkerFixtures.queuedShip("no-key", "harness", null),
                WorkerFixtures.queued("choose-colour", TaskKind.CAPTAIN, "harness", "HRN-5")));

        assertThatThrownBy(() -> dispatch("no-key", "implementation")).isInstanceOf(Refusal.class).hasMessageContaining("has no work key");
        assertThatThrownBy(() -> dispatch("choose-colour", "implementation")).isInstanceOf(Refusal.class).hasMessageContaining("captain item");
        assertThatThrownBy(() -> dispatch("no-key", null)).isInstanceOf(Refusal.class).hasMessageContaining("names its category");
        assertThatThrownBy(() -> dispatch("no-key", "flying")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("No dispatch category");
        assertThat(home.runtime().launches()).isEmpty();
    }

    @Test
    void launchesTheWorkerOfAProjectOnTheClaudeLoginItsRegistryEntryNamesOnceThatLoginIsReady() throws IOException {
        Path secondLogin = directory.resolve("logins/second");
        home = WorkerFixtures.homeWithHarnessOnTheLogin(directory.resolve("on-a-login"), "second", secondLogin);
        home.storingWithTheirItemsRead(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), WorkerFixtures.queuedShip("fit-mast", "EDI", "EDI-4")));

        dispatch("fit-lamp", "implementation");
        Launch onTheSecond = home.runtime().lastLaunch();
        dispatch("fit-mast", "implementation");
        Launch onTheDefault = home.runtime().lastLaunch();

        Login second = new Login(new LoginName("second"), secondLogin);
        assertThat(onTheSecond.login()).isEqualTo(second);
        assertThat(onTheDefault.login()).isEqualTo(new Login(LoginName.DEFAULT, null));
        assertThat(home.runtime().readinessChecks()).contains(second, new Login(LoginName.DEFAULT, null));
    }

    @Test
    void refusesADispatchOntoALoginThatIsNotReadyBeforeACopyABranchOrAWindowExists() throws IOException {
        home = WorkerFixtures.homeWithHarnessOnTheLogin(directory.resolve("on-a-login"), "second", directory.resolve("logins/second"));
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
        String notReady = "The Claude login second is not ready for a worker: claude auth status says it is not logged in;"
                + " run CLAUDE_CONFIG_DIR=/logins/second claude auth login, then try again.";
        home.runtime().loginIsNotReady(new LoginName("second"), notReady);

        assertThatThrownBy(() -> dispatch("fit-lamp", "implementation")).isInstanceOf(Refusal.class).hasMessage(notReady);

        Path clone = home.home().root().resolve("projects/harness");
        assertThat(home.runtime().launches()).isEmpty();
        assertThat(home.workersRoot().copies().resolve("harness/fit-lamp")).doesNotExist();
        assertThat(home.dispatches().of(new TaskId("fit-lamp"))).isEmpty();
        assertThat(FixtureRepository.at(clone).run("branch", "--list", "feature/HRN-3")).isBlank();
        assertThat(home.tasks().get(new TaskId("fit-lamp")).state()).isEqualTo(TaskState.QUEUED);
    }

    private DispatchOutcome dispatch(String task, String category) {
        DispatchRequest request = new DispatchRequest(category == null ? null : new CategoryId(category), "", List.of(), null);
        return home.dispatchTask().dispatch(TaskReference.parse(task), request, CallingSession.UNNAMED, Actor.PRIMARY);
    }
}
