package io.github.ythibos.edi.application.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.AnsweredQuestion;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import tools.jackson.databind.json.JsonMapper;

class DoItYourselfTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId DOOR = new TaskId("fit-door");
    private static final TaskId BEACON = new TaskId("light-beacon");
    private static final String REFUSED = "The guard refuses a change to the project harness under the rule guard.primary-project-change";

    @TempDir
    private Path directory;

    private TestHome home;
    private Path harness;
    private Path checkout;
    private Path jetty;

    @BeforeEach
    void registerTwoProjectsWithTheirClones() throws IOException {
        checkout = Files.createDirectories(directory.resolve("checkouts").resolve("harness"));
        home = TestHome.in(directory).registering("""
                projects:
                  - name: harness
                    base: main
                    delivery: local-branch
                    captainCheckout: %s
                  - name: jetty
                    base: main
                """.formatted(checkout));
        harness = Files.createDirectories(home.home().root().resolve("projects").resolve("harness"));
        jetty = Files.createDirectories(home.home().root().resolve("projects").resolve("jetty"));
        home.storing(List.of(WorkerFixtures.queuedShip(LAMP.value(), "harness", "HRN-3"), WorkerFixtures.queuedShip(DOOR.value(), "harness", "HRN-4"),
                WorkerFixtures.queuedShip(BEACON.value(), "jetty", "JTY-1")));
    }

    @Test
    void refusesThePrimaryEveryChangeToAProjectWithoutTheWordAndRecordsTheRefusal() {
        CallingSession session = primarySessionIn("Fit the lamp.");

        for (ToolCall change : changesTo(harness.resolve("lamp.txt"))) {
            assertThat(home.guardToolCall().checkForPrimary(change, session).reason()).as(change.toString())
                    .startsWith(REFUSED).contains("dispatch a worker", "--for do-it-yourself");
        }
        assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Edit", null, checkout.resolve("lamp.txt").toString(), directory), session).reason())
                .startsWith(REFUSED);
        assertThat(firings()).hasSize(changesTo(harness).size() + 1).containsOnly(tuple("guard.primary-project-change", "refused", null));
    }

    @Test
    void letsThePrimaryChangeAProjectAndReadItsFilesWhereTheCaptainsWordIsNotNeeded() {
        CallingSession session = primarySessionIn("Fit the lamp.");

        for (ToolCall call : List.of(new ToolCall("Read", null, harness.resolve("README.md").toString(), harness),
                new ToolCall("Bash", "git -C " + harness + " log --oneline -3", null, directory),
                new ToolCall("Bash", "grep -rn lamp " + harness + " > " + directory.resolve("found.txt"), null, directory),
                new ToolCall("Write", null, directory.resolve("notes.txt").toString(), harness),
                new ToolCall("Edit", null, home.home().root().resolve("memory").resolve("captain.md").toString(), harness))) {
            assertThat(home.guardToolCall().checkForPrimary(call, session)).as(call.toString()).isEqualTo(HookAnswer.PROCEED);
        }
        assertThat(firings()).isEmpty();
    }

    @Test
    void letsThePrimaryChangeTheProjectOfTheOneTaskTheCaptainToldItToDoItselfAndRecordsEachAllowance() {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        ToolCall edit = new ToolCall("Edit", null, harness.resolve("lamp.txt").toString(), harness);

        assertThat(home.guardToolCall().checkForPrimary(edit, session).reason()).startsWith(REFUSED);

        saidToDoItself(session, LAMP);

        for (ToolCall change : changesTo(harness.resolve("lamp.txt"))) {
            assertThat(home.guardToolCall().checkForPrimary(change, session)).as(change.toString()).isEqualTo(HookAnswer.PROCEED);
        }
        assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Write", null, checkout.resolve("lamp.txt").toString(), checkout), session))
                .isEqualTo(HookAnswer.PROCEED);
        assertThat(firings()).hasSize(changesTo(harness).size() + 2).startsWith(tuple("guard.primary-project-change", "refused", null))
                .endsWith(tuple("guard.primary-project-change", "allowed", LAMP.value()));
    }

    @Test
    void keepsRefusingAChangeTheWordDoesNotCover() {
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.", "Tidy my shell profile yourself.", "Go ahead with the door.");
        saidToDoItself(session, LAMP);
        home.captainsWord().record(session, new Citation.WholeMessage(2), null, null, CaptainWordAct.DO_IT_YOURSELF, Actor.PRIMARY);
        home.captainsWord().record(session, new Citation.WholeMessage(3), TaskReference.parse(DOOR.value()), null, null, Actor.PRIMARY);

        assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Edit", null, jetty.resolve("beacon.txt").toString(), jetty), session).reason())
                .startsWith("The guard refuses a change to the project jetty under the rule guard.primary-project-change");
        assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Bash", "cp lamp.txt " + jetty, null, harness), session).reason())
                .startsWith("The guard refuses a change to the project jetty under the rule guard.primary-project-change");
        assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Bash", "sed -i s/old/new/ lamp.txt " + jetty.resolve("beacon.txt"), null, harness),
                session).reason()).startsWith("The guard refuses a change to the projects harness and jetty under the rule guard.primary-project-change");
    }

    @Test
    void endsThePermissionWhenItsTaskIsDoneOrDroppedOrTheSessionEnds() {
        ToolCall edit = new ToolCall("Edit", null, harness.resolve("lamp.txt").toString(), harness);
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.", "Fit the door yourself too.");
        saidToDoItself(session, LAMP);

        home.putAt(LAMP, TaskStage.RETIRED);

        assertThat(home.guardToolCall().checkForPrimary(edit, session).reason()).startsWith(REFUSED);

        home.captainsWord().record(session, new Citation.WholeMessage(2), TaskReference.parse(DOOR.value()), null, CaptainWordAct.DO_IT_YOURSELF,
                Actor.PRIMARY);
        assertThat(home.guardToolCall().checkForPrimary(edit, session)).isEqualTo(HookAnswer.PROCEED);

        home.primaryHooks().dialogAnswered(session.id(), List.of(new AnsweredQuestion("Drop the door?", "drop fit-door", "")));
        home.dropTask().drop(TaskReference.parse(DOOR.value()), false, session, Actor.PRIMARY);

        assertThat(home.guardToolCall().checkForPrimary(edit, session).reason()).startsWith(REFUSED);

        CallingSession earlier = primarySessionIn("Light the beacon yourself.");
        home.captainsWord().record(earlier, new Citation.WholeMessage(1), TaskReference.parse(BEACON.value()), null, CaptainWordAct.DO_IT_YOURSELF,
                Actor.PRIMARY);
        CallingSession next = primarySessionIn("Carry on.");

        assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Write", null, jetty.resolve("beacon.txt").toString(), jetty), next).reason())
                .startsWith("The guard refuses a change to the project jetty");
    }

    @Test
    void takesTheCaptainsChoiceOfADialogOptionThatOpensWithTheActAndNamesTheTask() {
        CallingSession session = primarySessionIn("What now?");
        home.primaryHooks().dialogAnswered(session.id(), List.of(new AnsweredQuestion("Who fits the lamp?", "do-it-yourself fit-lamp", "")));

        assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Write", null, harness.resolve("lamp.txt").toString(), harness), session))
                .isEqualTo(HookAnswer.PROCEED);
    }

    @Test
    void liftsNoActThatNeedsItsOwnWord() throws IOException {
        Files.createDirectories(home.home().coreTokenFile().getParent());
        Files.writeString(home.home().coreTokenFile(), "home-token-for-the-test-only\n");
        CallingSession session = primarySessionIn("Fit the lamp yourself, EDI.");
        saidToDoItself(session, LAMP);

        for (String command : List.of("git -C " + harness + " push origin main", "git -C " + harness + " push --force origin feature/HRN-3",
                "gh pr merge 7 --squash", "pkill java", "tmux kill-server", "tmux new-session -d", "cat " + home.home().coreTokenFile(),
                "git -C " + harness + " commit --no-verify -m 'HRN-3 Fit the lamp'", "edi hook user-prompt-submit")) {
            assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Bash", command, null, harness), session).reason()).as(command)
                    .startsWith("The guard refuses").doesNotContain("guard.primary-project-change");
        }
        assertThatThrownBy(() -> home.captainsWord().requireOnTask(session, LAMP, CaptainWordAct.DROP)).isInstanceOf(Refusal.class);
        assertThatThrownBy(() -> home.captainsWord().requireOnTask(session, LAMP, CaptainWordAct.DISCARD_WORK)).isInstanceOf(Refusal.class);
        assertThatThrownBy(() -> home.captainsWord().requireSaidForActOnTask(session, LAMP, CaptainWordAct.EFFORT_ABOVE_HIGH)).isInstanceOf(Refusal.class);
    }

    @Test
    void keepsAWordToDoWorkOnNoTaskFromAnyActOnTheHome() {
        CallingSession session = primarySessionIn("Tidy my shell profile yourself.");
        home.captainsWord().record(session, new Citation.WholeMessage(1), null, null, CaptainWordAct.DO_IT_YOURSELF, Actor.PRIMARY);

        for (CaptainWordAct act : List.of(CaptainWordAct.TOUCH_A_SECRET, CaptainWordAct.DELETE_UNLANDED_BRANCH, CaptainWordAct.STOP_RUNNING_WORKERS)) {
            assertThatThrownBy(() -> home.captainsWord().requireOnTheHome(session, act)).as(act.word()).isInstanceOf(Refusal.class);
        }
        assertThat(home.guardToolCall().checkForPrimary(new ToolCall("Edit", null, harness.resolve("lamp.txt").toString(), harness), session).reason())
                .startsWith(REFUSED);
    }

    @Test
    void sendsEveryToolThatWritesAFileForThePrimaryToTheGuard() throws IOException {
        try (InputStream settings = getClass().getClassLoader().getResourceAsStream("claude/primary/settings.json")) {
            String matcher = new JsonMapper().readTree(settings).path("hooks").path("PreToolUse").path(0).path("matcher").asString();

            assertThat(matcher.split("\\|")).contains("Write", "Edit", "MultiEdit", "NotebookEdit", "Bash", "Monitor");
        }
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

    private void saidToDoItself(CallingSession session, TaskId task) {
        home.captainsWord().record(session, new Citation.WholeMessage(1), TaskReference.parse(task.value()), null, CaptainWordAct.DO_IT_YOURSELF,
                Actor.PRIMARY);
    }

    private CallingSession primarySessionIn(String... typed) {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        List.of(typed).forEach(prompt -> home.primaryHooks().promptSubmitted(session, prompt));
        return new CallingSession(session);
    }

    private List<Tuple> firings() {
        return home.jdbc().sql("select rule, outcome, task_id from rule_fired order by number")
                .query((row, _) -> tuple(row.getString(1), row.getString(2), row.getString(3)))
                .list();
    }
}
