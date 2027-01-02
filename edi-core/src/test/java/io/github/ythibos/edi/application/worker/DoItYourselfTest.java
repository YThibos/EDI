package io.github.ythibos.edi.application.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.application.decision.GivenAnswer;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.application.primary.TakeTaskItself.TakenTask;
import io.github.ythibos.edi.application.worker.SteerWorker.StoredSteer;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.AnsweredQuestion;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.ChangeCause;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.ValidationFixtures;
import io.github.ythibos.edi.testing.WorkerFixtures;
import tools.jackson.databind.json.JsonMapper;

@Tag("adapter")
class DoItYourselfTest {

    private static final String DELIVERS_LOCALLY = "delivery: local-branch";
    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId DOOR = new TaskId("fit-door");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final String REFUSED = "The guard refuses a change to ";
    private static final String RULE = " under the rule guard.primary-project-change";

    @TempDir
    private Path directory;

    private TestHome home;
    private Path clone;

    @BeforeEach
    void queueTwoShipsOnAProjectThatDeliversLocallyWithItsClone() throws IOException {
        home = WorkerFixtures.harnessWith(WorkerFixtures.homeWithProjects(directory), DELIVERS_LOCALLY);
        home.storing(List.of(WorkerFixtures.queuedShip(LAMP.value(), "harness", "HRN-3"), WorkerFixtures.queuedShip(DOOR.value(), "harness", "HRN-4")));
        clone = home.registry().entryOf(HARNESS).projectClone();
    }

    @Test
    void refusesThePrimaryEveryChangeToAProjectWithoutTheWordAndRecordsEachRefusal() {
        CallingSession session = primarySessionIn("Fit the lamp.");

        for (ToolCall change : changesTo(clone.resolve("lamp.txt"))) {
            assertThat(guarded(change, session).reason()).as(change.toString())
                    .startsWith(REFUSED + "the project harness" + RULE).contains("dispatch a worker", "--for do-it-yourself", "edi task take");
        }
        assertThat(firings()).hasSize(changesTo(clone).size()).containsOnly(tuple("guard.primary-project-change", "refused", null));
    }

    @Test
    void letsThePrimaryReadAProjectAndWriteOutsideEveryProject() {
        CallingSession session = primarySessionIn("Fit the lamp.");

        for (ToolCall call : List.of(new ToolCall("Read", null, clone.resolve("README.md").toString(), clone),
                new ToolCall("Bash", "git -C " + clone + " log --oneline -3", null, directory),
                new ToolCall("Bash", "grep -rn lamp " + clone + " > " + directory.resolve("found.txt"), null, directory),
                new ToolCall("Write", null, directory.resolve("notes.txt").toString(), clone),
                new ToolCall("Edit", null, home.home().root().resolve("memory").resolve("captain.md").toString(), clone),
                new ToolCall("Write", null, home.workersRoot().taskDirectory(LAMP).resolve("report.md").toString(), clone))) {
            assertThat(guarded(call, session)).as(call.toString()).isEqualTo(HookAnswer.PROCEED);
        }
        assertThat(firings()).isEmpty();
    }

    @Test
    void takesTheTaskOnlyOnTheCaptainsWordForItAndLetsThePrimaryChangeItsIsolatedCopyAlone() throws IOException {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.", "Go ahead with the lamp.");
        home.captainsWord().record(session, new Citation.WholeMessage(2), TaskReference.parse(LAMP.value()), null, null, Actor.PRIMARY);

        assertThatThrownBy(() -> taken(session, LAMP)).isInstanceOf(Refusal.class).hasMessageContaining("do-it-yourself");

        saidToDoItself(session, LAMP, 1);
        TakenTask taken = taken(session, LAMP);

        assertThat(taken.copy()).isEqualTo(home.workersRoot().copyOf(HARNESS, LAMP)).isDirectory();
        assertThat(FixtureRepository.at(taken.copy()).run("branch", "--show-current").strip()).isEqualTo("feature/HRN-3");
        assertThat(FixtureRepository.at(taken.copy()).run("config", "core.hooksPath").strip()).isNotEmpty();
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.WORKING);
        for (ToolCall change : changesTo(taken.copy().resolve("lamp.txt"))) {
            assertThat(guarded(change, session)).as(change.toString()).isEqualTo(HookAnswer.PROCEED);
        }
        assertThat(firings()).hasSize(changesTo(taken.copy()).size()).containsOnly(tuple("guard.primary-project-change", "allowed", LAMP.value()));
        assertThat(guarded(new ToolCall("Edit", null, clone.resolve("lamp.txt").toString(), clone), session).reason())
                .startsWith(REFUSED + "the project harness" + RULE);
        assertThat(guarded(new ToolCall("Bash", "cp lamp.txt " + clone, null, taken.copy()), session).reason())
                .startsWith(REFUSED + "the project harness" + RULE);
        assertThatThrownBy(() -> dispatchedIn(session, LAMP)).isInstanceOf(Refusal.class).hasMessageContaining("is the primary's own");
    }

    @Test
    void needsASecondWordForASecondTask() {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        Path lampsCopy = taken(session, LAMP).copy();
        Path doorsCopy = home.workersRoot().copyOf(HARNESS, DOOR);

        assertThatThrownBy(() -> taken(session, DOOR)).isInstanceOf(Refusal.class).hasMessageContaining("fit-door");
        assertThat(guarded(new ToolCall("Write", null, doorsCopy.resolve("door.txt").toString(), doorsCopy), session).reason())
                .startsWith(REFUSED + "the isolated copy of fit-door" + RULE);
        assertThat(guarded(new ToolCall("Bash", "cp lamp.txt " + doorsCopy.resolve("door.txt"), null, lampsCopy), session).reason())
                .startsWith(REFUSED + "the isolated copy of fit-door" + RULE);
        assertThat(guarded(new ToolCall("Bash", "sed -i s/dim/lit/ lamp.txt " + doorsCopy.resolve("door.txt"), null, lampsCopy), session).reason())
                .startsWith(REFUSED + "the isolated copy of fit-door and the isolated copy of fit-lamp" + RULE);
    }

    @Test
    void readsTheEdiHomeInAShellWriteTargetAsTheHomeItNames() {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        taken(session, LAMP);
        String doorsCopy = "workers/copies/harness/" + DOOR.value() + "/door.txt";

        for (String home : List.of("$EDI_HOME/", "${EDI_HOME}/")) {
            assertThat(guarded(new ToolCall("Bash", "echo lit > " + home + doorsCopy, null, directory), session).reason()).as(home)
                    .startsWith(REFUSED + "the isolated copy of fit-door" + RULE);
            assertThat(guarded(new ToolCall("Bash", "echo lit > " + home + "workers/copies/harness/" + LAMP.value() + "/lamp.txt", null, directory), session))
                    .as(home).isEqualTo(HookAnswer.PROCEED);
        }
    }

    @Test
    void endsThePermissionWhenThePrimaryFinishesTheTask() throws IOException {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        TakenTask taken = taken(session, LAMP);
        ToolCall edit = new ToolCall("Edit", null, taken.copy().resolve("lamp.txt").toString(), taken.copy());
        itsProjectDeliversDraftsForReviewFromNowOn();

        assertThatThrownBy(() -> home.finishTaskItself().finish(TaskReference.parse(LAMP.value()), Actor.PRIMARY)).isInstanceOf(Refusal.class);
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.WORKING);

        finished(taken);

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(guarded(edit, session).reason()).startsWith(REFUSED + "the isolated copy of fit-lamp" + RULE);
    }

    @Test
    void wakesThePrimaryOnceForEachMergeThatMovesTheBaseUnderATaskItFinished() throws IOException {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        finished(taken(session, LAMP));
        MergeRequestView hull = anotherRequestMergedIntoMainBeside(LAMP, 90, "c0ffee1");

        assertThat(baseMovedByTheMergeOf(hull)).isEmpty();
        assertThat(baseMovedByTheMergeOf(hull)).isEmpty();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(primaryTaskChangingWakes()).extracting(Wake::detail).singleElement().asString()
                .startsWith("its base moved: ").contains(hull.address().toString(), "was merged into main");

        home.finishTaskItself().finish(TaskReference.parse(LAMP.value()), Actor.PRIMARY);
        MergeRequestView mast = anotherRequestMergedIntoMainBeside(LAMP, 91, "decade2");
        baseMovedByTheMergeOf(mast);

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(primaryTaskChangingWakes()).extracting(Wake::detail).satisfiesExactly(
                first -> assertThat(first).contains(hull.address().toString()),
                second -> assertThat(second).contains(mast.address().toString(), "was merged into main"));
    }

    @Test
    void wakesThePrimaryOnceWhenTheRequestOfATaskItFinishedChangesWithoutAWorker() throws IOException {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        finished(taken(session, LAMP));

        assertThat(changedWithoutAWorker(LAMP, ChangeCause.REQUEST_HEAD_MOVED)).isEmpty();
        assertThat(changedWithoutAWorker(LAMP, ChangeCause.REQUEST_HEAD_MOVED)).isEmpty();

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(primaryTaskChangingWakes()).extracting(Wake::detail).containsExactly("its request's head moved");
    }

    @Test
    void steersTheWorkerOfAWorkersTaskWhoseBaseAMergeMovesAndWakesNoPrimaryForIt() throws IOException {
        itsProjectDeliversDraftsForReviewFromNowOn();
        Worker worker = dispatched(DOOR).launched().worker();
        WorkerFixtures.opensTheDraftOf(home, worker);
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "The door is fitted.");
        MergeRequestView hull = anotherRequestMergedIntoMainBeside(DOOR, 90, "c0ffee1");

        assertThat(baseMovedByTheMergeOf(hull)).singleElement()
                .satisfies(steer -> assertThat(steer.message().body()).contains(hull.address().toString(), "was merged into main"));
        assertThat(home.tasks().get(DOOR).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(primaryTaskChangingWakes()).isEmpty();
    }

    @Test
    void launchesNoWorkerIntoATaskThePrimaryTookWhileItsDispatchWasDeferred() throws IOException {
        WorkerFixtures.harnessWith(home, DELIVERS_LOCALLY, "capacity: 1");
        Worker door = dispatched(DOOR).launched().worker();
        assertThat(dispatched(LAMP).wasDeferred()).isTrue();
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        taken(session, LAMP);
        WorkerFixtures.opensTheDraftOf(home, door);
        home.recordStatus().report(door.id(), StatusState.DONE, null, null, "The door is fitted.");

        assertThat(home.launchDeferredDispatches().launchWhereThereIsRoom()).isEmpty();

        assertThat(home.workers().latestOf(LAMP)).isEmpty();
        assertThat(home.eventTypesOf(LAMP)).doesNotContain("DeferredLaunchFailed");
        assertThatThrownBy(() -> home.launchWorker().launch(home.dispatches().of(LAMP).orElseThrow(), "a place came free", Actor.CORE))
                .isInstanceOf(Refusal.class).hasMessageContaining("fit-lamp is the primary's own");
        assertThat(home.workers().latestOf(LAMP)).isEmpty();
    }

    @Test
    void handsATaskThePrimaryTookToAWorkerInItsCopyOnceTheWordIsNoLongerInTheSession() throws IOException {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        TakenTask taken = taken(session, LAMP);
        FixtureRepository.at(taken.copy()).write("lamp.txt", "half fitted\n").commit("HRN-3 Start fitting the lamp");

        assertThatThrownBy(() -> dispatchedIn(session, LAMP)).isInstanceOf(Refusal.class)
                .hasMessageContaining("fit-lamp is the primary's own").hasMessageContaining("edi task finish");

        CallingSession next = primarySessionIn("Let a worker finish the lamp.");
        DispatchOutcome.Launched launched = dispatchedIn(next, LAMP).launched();

        assertThat(launched.worker().id().task()).isEqualTo(LAMP);
        assertThat(launched.worktree()).isEqualTo(taken.copy());
        assertThat(launched.branch()).isEqualTo(taken.branch());
        assertThat(FixtureRepository.at(taken.copy()).run("log", "-1", "--format=%s").strip()).isEqualTo("HRN-3 Start fitting the lamp");
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.WORKING);
        assertThatThrownBy(() -> home.finishTaskItself().finish(TaskReference.parse(LAMP.value()), Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("fit-lamp is not the primary's own");
    }

    @Test
    void takesNoShipThatDeliversADraftForReviewSinceOnlyAWorkerValidatesIt() throws IOException {
        itsProjectDeliversDraftsForReviewFromNowOn();
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);

        assertThatThrownBy(() -> taken(session, LAMP)).isInstanceOf(Refusal.class)
                .hasMessageContaining("it delivers a draft for review, which only a passed validation opens, and only a worker runs edi validate");
        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.QUEUED);
        assertThat(home.workersRoot().copyOf(HARNESS, LAMP)).doesNotExist();
    }

    @Test
    void letsThePrimaryRepairARegistryItCannotReadAndStillGuardsTheCopiesOfTasks() throws IOException {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        Files.writeString(home.home().projectRegistry(), "projects: [ { name: harness\n");
        Path doorsCopy = home.workersRoot().copyOf(HARNESS, DOOR);

        assertThat(guarded(new ToolCall("Read", null, clone.resolve("README.md").toString(), clone), session)).isEqualTo(HookAnswer.PROCEED);
        assertThat(guarded(new ToolCall("Edit", null, home.home().projectRegistry().toString(), directory), session)).isEqualTo(HookAnswer.PROCEED);
        assertThat(guarded(new ToolCall("Write", null, doorsCopy.resolve("door.txt").toString(), doorsCopy), session).reason())
                .startsWith(REFUSED + "the isolated copy of fit-door" + RULE);
    }

    @Test
    void endsThePermissionWhenTheTaskIsDroppedOrTheSessionEnds() throws IOException {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.", "Fit the door yourself too.");
        saidToDoItself(session, LAMP, 1);
        TakenTask lamp = taken(session, LAMP);
        saidToDoItself(session, DOOR, 2);
        TakenTask door = taken(session, DOOR);
        ToolCall lampEdit = new ToolCall("Edit", null, lamp.copy().resolve("lamp.txt").toString(), lamp.copy());
        ToolCall doorEdit = new ToolCall("Edit", null, door.copy().resolve("door.txt").toString(), door.copy());
        itsProjectDeliversDraftsForReviewFromNowOn();

        home.primaryHooks().dialogAnswered(session.id(), PromptId.UNNAMED, List.of(new AnsweredQuestion("Drop the door?", "drop fit-door", "")));
        home.dropTask().drop(TaskReference.parse(DOOR.value()), false, session, Actor.PRIMARY);

        assertThat(guarded(doorEdit, session).reason()).startsWith(REFUSED + "the isolated copy of fit-door" + RULE);
        assertThat(guarded(lampEdit, session)).isEqualTo(HookAnswer.PROCEED);

        CallingSession next = primarySessionIn("Carry on with the lamp yourself.");

        assertThat(guarded(lampEdit, next).reason()).startsWith(REFUSED + "the isolated copy of fit-lamp" + RULE);

        saidToDoItself(next, LAMP, 1);

        assertThat(guarded(lampEdit, next)).isEqualTo(HookAnswer.PROCEED);
    }

    @Test
    void takesTheCaptainsChoiceOfADialogOptionThatOpensWithTheActAndNamesTheTask() {
        CallingSession session = primarySessionIn("What now?");
        home.primaryHooks().dialogAnswered(session.id(), PromptId.UNNAMED, List.of(new AnsweredQuestion("Who fits the lamp?", "do-it-yourself fit-lamp", "")));

        TakenTask taken = taken(session, LAMP);

        assertThat(guarded(new ToolCall("Write", null, taken.copy().resolve("lamp.txt").toString(), taken.copy()), session)).isEqualTo(HookAnswer.PROCEED);
    }

    @Test
    void holdsATaskThePrimaryFinishesAgainstTheCriteriaOfItsItemToo() throws IOException {
        home.forge().holdsTheIssueKeyed(WorkKey.parse("HRN-3"), "## Acceptance criteria\n\n1. The lamp lights.\n");
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        TakenTask taken = taken(session, LAMP);

        assertThatThrownBy(() -> finished(taken)).isInstanceOf(Refusal.class).hasMessageContaining("has no line for criterion 1 of the item");

        Files.writeString(taken.taskDirectory().resolve("report.md"), "## Acceptance criteria\n\n1. Not met: the bulb is broken\n");
        home.finishTaskItself().finish(TaskReference.parse(LAMP.value()), Actor.PRIMARY);

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.DELIVERED);
        assertThat(home.decisions().everyOneOfTask(LAMP)).singleElement()
                .satisfies(decision -> assertThat(decision.card().context()).contains("the bulb is broken"));

        home.answerDecision().answer(new TaskReference.ById(LAMP), new GivenAnswer("A", new OptionKey('A'), "", AnswerChannel.CHAT), Actor.PRIMARY);

        assertThat(home.tasks().get(LAMP).stage()).isEqualTo(TaskStage.CHANGING);
        assertThat(primaryTaskChangingWakes()).extracting(Wake::detail).containsExactly("the captain did not accept it with acceptance criteria not met");
    }

    @Test
    void finishesOnlyATaskThePrimaryTook() {
        assertThatThrownBy(() -> home.finishTaskItself().finish(TaskReference.parse(DOOR.value()), Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("fit-door is not the primary's own");
    }

    @Test
    void liftsNoActThatNeedsItsOwnWord() throws IOException {
        Files.createDirectories(home.home().coreTokenFile().getParent());
        Files.writeString(home.home().coreTokenFile(), "home-token-for-the-test-only\n");
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP, 1);
        Path copy = taken(session, LAMP).copy();

        for (String command : List.of("git push origin main", "git push --force origin feature/HRN-3", "gh pr merge 7 --squash", "pkill java",
                "tmux kill-server", "tmux new-session -d", "cat " + home.home().coreTokenFile(), "git commit --no-verify -m 'HRN-3 Fit the lamp'",
                "edi hook user-prompt-submit")) {
            assertThat(guarded(new ToolCall("Bash", command, null, copy), session).reason()).as(command)
                    .startsWith("The guard refuses").doesNotContain("guard.primary-project-change");
        }
        assertThatThrownBy(() -> home.captainsWord().requireOnTask(session, LAMP, CaptainWordAct.DROP)).isInstanceOf(Refusal.class);
        assertThatThrownBy(() -> home.captainsWord().requireOnTask(session, LAMP, CaptainWordAct.DISCARD_WORK)).isInstanceOf(Refusal.class);
        assertThatThrownBy(() -> home.captainsWord().requireSaidForActOnTask(session, LAMP, CaptainWordAct.EFFORT_ABOVE_HIGH)).isInstanceOf(Refusal.class);
    }

    @Test
    void keepsAWordToDoWorkOnNoTaskFromAnyActOnTheHomeAndFromEveryProject() {
        CallingSession session = primarySessionIn("Tidy my shell profile yourself.");
        home.captainsWord().record(session, new Citation.WholeMessage(1), null, null, CaptainWordAct.DO_IT_YOURSELF, Actor.PRIMARY);

        for (CaptainWordAct act : List.of(CaptainWordAct.TOUCH_A_SECRET, CaptainWordAct.DELETE_UNLANDED_BRANCH, CaptainWordAct.STOP_RUNNING_WORKERS)) {
            assertThatThrownBy(() -> home.captainsWord().requireOnTheHome(session, act)).as(act.word()).isInstanceOf(Refusal.class);
        }
        assertThat(guarded(new ToolCall("Edit", null, clone.resolve("lamp.txt").toString(), clone), session).reason())
                .startsWith(REFUSED + "the project harness" + RULE);
        assertThatThrownBy(() -> taken(session, LAMP)).isInstanceOf(Refusal.class);
    }

    @Test
    void sendsEveryToolThatWritesAFileForThePrimaryToTheGuard() throws IOException {
        try (InputStream settings = getClass().getClassLoader().getResourceAsStream("claude/primary/settings.json")) {
            String matcher = new JsonMapper().readTree(settings).path("hooks").path("PreToolUse").path(0).path("matcher").asString();

            assertThat(matcher.split("\\|")).contains("Write", "Edit", "MultiEdit", "NotebookEdit", "Bash", "Monitor");
        }
    }

    private HookAnswer guarded(ToolCall call, CallingSession session) {
        return home.guardToolCall().checkForPrimary(call, session);
    }

    private List<ToolCall> changesTo(Path file) {
        return List.of(new ToolCall("Write", null, file.toString(), directory),
                new ToolCall("Edit", null, file.toString(), directory),
                new ToolCall("MultiEdit", null, file.getFileName().toString(), file.getParent()),
                new ToolCall("NotebookEdit", null, file.toString(), directory),
                new ToolCall("Bash", "echo lit > " + file, null, directory),
                new ToolCall("Bash", "sed -i s/dim/lit/ " + file.getFileName(), null, file.getParent()),
                new ToolCall("Bash", "cp " + directory.resolve("lamp.txt") + " " + file, null, directory),
                new ToolCall("Monitor", "tee -a " + file + " < /dev/null", null, directory));
    }

    private TakenTask taken(CallingSession session, TaskId task) {
        return home.takeTaskItself().take(TaskReference.parse(task.value()), CategoryId.IMPLEMENTATION, session, Actor.PRIMARY);
    }

    private void saidToDoItself(CallingSession session, TaskId task, int message) {
        home.captainsWord().record(session, new Citation.WholeMessage(message), TaskReference.parse(task.value()), null, CaptainWordAct.DO_IT_YOURSELF,
                Actor.PRIMARY);
    }

    private void finished(TakenTask taken) throws IOException {
        itsProjectDeliversDraftsForReviewFromNowOn();
        FixtureRepository.at(taken.copy()).write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
        Files.writeString(taken.taskDirectory().resolve("report.md"), "The lamp is fitted.\n\n## After the merge\n\nNothing.\n\nworked: 10:00 -> 10:30 = 0h30m\n");
        opensTheDraftOf(taken);
        home.finishTaskItself().finish(TaskReference.parse(taken.task().value()), Actor.PRIMARY);
    }

    private void itsProjectDeliversDraftsForReviewFromNowOn() throws IOException {
        WorkerFixtures.harnessWith(home);
    }

    private void opensTheDraftOf(TakenTask taken) throws IOException {
        ProjectEntry project = home.registry().entryOf(HARNESS);
        RegisteredForge forge = project.requireForge();
        String head = FixtureRepository.at(taken.copy()).head();
        home.validations().save(ValidationFixtures.passed(taken.task(), home.validations().nextId().value(), head));
        home.forge(forge.repository().kind()).opensADraft(forge, taken.branch(), project.requireBase(), head);
    }

    private MergeRequestView anotherRequestMergedIntoMainBeside(TaskId task, int number, String landed) {
        MergeRequestAddress address = new MergeRequestAddress(home.deliveries().of(task).orElseThrow().address().repository(), number);
        return new MergeRequestView(address, MergeRequestState.MERGED, false, "feature/HRN-" + number, "main", landed, HeadChecks.UNDECIDED,
                Mergeability.UNDECIDED, landed, home.clock().now(), List.of());
    }

    private List<StoredSteer> baseMovedByTheMergeOf(MergeRequestView merged) {
        List<StoredSteer> steered = new ArrayList<>();
        home.inOneTransaction(() -> steered.addAll(home.baseMoves().afterTheMergeOf(merged, Actor.CORE, home.clock().now())));
        return steered;
    }

    private Optional<StoredSteer> changedWithoutAWorker(TaskId task, ChangeCause cause) {
        List<StoredSteer> steered = new ArrayList<>();
        home.inOneTransaction(() -> home.steerWorker().changedWithoutItsWorker(task, cause, Actor.CORE, home.clock().now()).ifPresent(steered::add));
        return steered.stream().findFirst();
    }

    private List<Wake> primaryTaskChangingWakes() {
        return home.wakes().unacknowledged().stream().map(QueuedWake::wake).filter(wake -> wake.kind() == WakeKind.PRIMARY_TASK_CHANGING).toList();
    }

    private DispatchOutcome dispatched(TaskId task) {
        return dispatchedIn(CallingSession.UNNAMED, task);
    }

    private DispatchOutcome dispatchedIn(CallingSession session, TaskId task) {
        return home.dispatchTask().dispatch(TaskReference.parse(task.value()), new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null, false),
                session, Actor.PRIMARY);
    }

    private CallingSession primarySessionIn(String... typed) {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        List.of(typed).forEach(prompt -> home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, prompt, null));
        return new CallingSession(session);
    }

    private List<Tuple> firings() {
        return home.jdbc().sql("select rule, outcome, task_id from rule_fired order by number")
                .query((row, _) -> tuple(row.getString(1), row.getString(2), row.getString(3)))
                .list();
    }
}
