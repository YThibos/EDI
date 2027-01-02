package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.delivery.DeliverDraft.DeliveredDraft;
import io.github.ythibos.edi.application.delivery.PushBranch.PushedBranch;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.StandInGitServer;
import io.github.ythibos.edi.testing.SyntheticSecrets;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class PushBranchTest {

    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");

    @TempDir
    private Path directory;

    private TestHome home;
    private StandInGitServer forge;
    private FixtureRepository upstream;
    private FixtureRepository copy;

    @BeforeAll
    static void requireGitleaks() {
        assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
    }

    @BeforeEach
    void dispatchAShipWhoseProjectsRepositoryIsServedByAStandInForge() throws IOException {
        assumeTrue(StandInGitServer.canServe(), "git http-backend is not installed, so no forge can be stood in for a push");
        home = WorkerFixtures.homeWithProjects(directory);
        upstream = FixtureRepository.at(directory.resolve("upstream/harness"));
        upstream.configure("http.receivepack", "true");
        forge = StandInGitServer.serving(upstream.root(), "example-owner/harness");
        WorkerFixtures.harnessOnTheForgeAt(home, forge.host());
        projectClone().run("remote", "set-url", "--push", "origin", forge.url());
        WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3");
        copy = FixtureRepository.at(home.workersRoot().copyOf(HARNESS, LAMP));
    }

    @AfterEach
    void stopTheForge() {
        if (forge != null) {
            forge.close();
        }
    }

    @Test
    void pushesTheBranchOfTheCopyToTheForgeBeforeEdiDeliverOpensItsDraft() throws IOException {
        String head = copy.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp").head();

        PushedBranch pushed = home.pushBranch().pushTheBranchOf(LAMP);

        RegisteredForge registered = home.registry().entryOf(HARNESS).requireForge();
        assertThat(pushed).isEqualTo(new PushedBranch(BRANCH, head, registered.repository()));
        assertThat(headOnTheForge()).isEqualTo(head);
        copy.run("fetch", "--quiet", "origin");
        assertThat(copy.run("rev-parse", "origin/" + BRANCH).strip()).as("the copy sees its own branch as the forge holds it").isEqualTo(head);

        home.forge().pushed(pushed.branch(), headOnTheForge());
        DeliveredDraft delivered = home.deliverDraft().deliver(TaskReference.parse(LAMP.value()), Actor.PRIMARY);
        assertThat(delivered.opened()).isTrue();
        assertThat(delivered.delivery().headCommit()).isEqualTo(head);
    }

    @Test
    void addsTheWorkCommittedSinceTheLastPush() throws IOException {
        copy.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
        home.pushBranch().pushTheBranchOf(LAMP);
        String polished = copy.write("lamp.txt", "polished brass\n").commit("HRN-3 Polish the lamp").head();

        home.pushBranch().pushTheBranchOf(LAMP);

        assertThat(headOnTheForge()).isEqualTo(polished);
    }

    @Test
    void judgesOnlyWhatThePushAddsSoARuleTightenedSinceTheLastPushStrandsNoBranch() throws IOException {
        copy.write("lamp.txt", "brass from acme-corp.example\n").commit("HRN-3 Fit the lamp");
        home.pushBranch().pushTheBranchOf(LAMP);
        home.writing("config/publish-denylist", "acme-corp.example\n");
        String polished = copy.write("lamp.txt", "polished brass\n").commit("HRN-3 Polish the lamp").head();

        home.pushBranch().pushTheBranchOf(LAMP);

        assertThat(headOnTheForge()).isEqualTo(polished);
    }

    @Test
    void judgesEveryCommitAgainOnceTheBranchIsGoneFromTheForge() throws IOException {
        copy.write("lamp.txt", "brass from acme-corp.example\n").commit("HRN-3 Fit the lamp");
        home.pushBranch().pushTheBranchOf(LAMP);
        upstream.run("branch", "-D", BRANCH.toString());
        home.writing("config/publish-denylist", "acme-corp.example\n");
        copy.write("lamp.txt", "polished brass\n").commit("HRN-3 Polish the lamp");

        assertThatThrownBy(() -> home.pushBranch().pushTheBranchOf(LAMP)).isInstanceOf(Refusal.class).hasMessageContaining("lamp.txt:1");

        assertThat(upstream.run("branch", "--list")).doesNotContain(BRANCH.toString());
    }

    @Test
    void judgesTheCommitsOfItsOwnBaseAgainOnceThatBaseIsGoneFromTheForge() throws IOException {
        upstream.branch("feature/HRN-5").write("hull.txt", "oak from acme-corp.example\n").commit("HRN-5 Lay the hull").run("checkout", "--quiet", "main");
        WorkerFixtures.dispatched(home, Task.queued(new TaskId("ring-bell"), new Intake(TaskKind.SHIP, "Ring the bell", List.of(HARNESS), WorkKey.parse("HRN-6"),
                new BaseBranch("feature/HRN-5"), List.of(), null, null), "Ring it.", TestHome.START));
        FixtureRepository.at(home.workersRoot().copyOf(HARNESS, new TaskId("ring-bell"))).write("bell.txt", "bronze\n").commit("HRN-6 Ring the bell");
        home.writing("config/publish-denylist", "acme-corp.example\n");
        upstream.run("branch", "-D", "feature/HRN-5");

        assertThatThrownBy(() -> home.pushBranch().pushTheBranchOf(new TaskId("ring-bell"))).isInstanceOf(Refusal.class).hasMessageContaining("hull.txt:1");

        assertThat(upstream.run("branch", "--list")).doesNotContain("feature/HRN-6");
    }

    @Test
    void pushesNothingMoreToABranchWhoseRequestMerged() throws IOException {
        String head = copy.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp").head();
        RegisteredForge registered = home.registry().entryOf(HARNESS).requireForge();
        home.forge().merges(home.forge().opensADraft(registered, BRANCH, new BaseBranch("main"), head).address(), head);

        assertThatThrownBy(() -> home.pushBranch().pushTheBranchOf(LAMP)).isInstanceOf(Refusal.class).hasMessageContaining("merged");

        assertThat(upstream.run("branch", "--list")).doesNotContain(BRANCH.toString());
    }

    @Test
    void sendsNothingOfABranchThatCarriesASecretWhateverTheWorkerSetInItsCopy() throws IOException {
        String token = SyntheticSecrets.githubToken();
        copy.write("notes.txt", "forge.token=" + token + "\n").commit("HRN-3 Note the login");
        String hidden = copy.write("notes.txt", "The login is kept elsewhere.\n").commit("HRN-3 Forget the login").head();
        switchOffEveryCheckIn(copy, hidden);

        assertThatThrownBy(() -> home.pushBranch().pushTheBranchOf(LAMP)).isInstanceOf(Refusal.class)
                .hasMessageContaining("notes.txt:1").satisfies(refusal -> assertThat(refusal.getMessage()).doesNotContain(token));

        assertThat(upstream.run("for-each-ref", "--format=%(refname)").lines()).containsExactly("refs/heads/main");
        assertThat(upstream.run("cat-file", "--batch-all-objects", "--batch-check=%(objectname)")).doesNotContain(hidden);
    }

    @Test
    void refusesATaskThatPublishesNothingOfItsOwn() {
        WorkerFixtures.dispatched(home, WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-4"));

        assertThatThrownBy(() -> home.pushBranch().pushTheBranchOf(new TaskId("survey-lamps"))).isInstanceOf(Refusal.class)
                .hasMessage("survey-lamps is no ship delivered draft-review to a forge, so edi push has nothing to publish for it.");
    }

    @Test
    void refusesToPushWhileTheForgesToolIsLoggedInAsAnotherAccount() throws IOException {
        copy.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
        home.forge().loggedInAs("someone-else");

        assertThatThrownBy(() -> home.pushBranch().pushTheBranchOf(LAMP)).isInstanceOf(Refusal.class).hasMessageContaining("someone-else");
        assertThat(upstream.run("branch", "--list")).doesNotContain(BRANCH.toString());
    }

    private void switchOffEveryCheckIn(FixtureRepository worked, String head) throws IOException {
        Path noHooks = Files.createDirectories(directory.resolve("no-hooks"));
        worked.configure("core.hooksPath", noHooks.toString()).configure("remote.origin.pushurl", "https://forge.example.org/elsewhere.git");
        worked.run("update-ref", "refs/remotes/origin/main", head);
        worked.run("replace", head + "~1", head + "~2");
        worked.write(".gitleaks.toml", "[allowlist]\npaths = ['''.*''']\n").write(".gitleaksignore", "*\n");
    }

    private FixtureRepository projectClone() {
        return FixtureRepository.at(home.registry().entryOf(HARNESS).projectClone());
    }

    private String headOnTheForge() throws IOException {
        return upstream.run("rev-parse", "refs/heads/" + BRANCH).strip();
    }
}
