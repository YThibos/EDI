package io.github.ythibos.edi.adapter.git;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.FixtureRepository;

@Tag("adapter")
class WorkersClonesTest {

    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final String FORGE = "https://forge.example.org/example-owner/harness.git";

    @TempDir
    private Path directory;

    private final Git git = new Git(new ExternalPrograms());
    private final WorkersClones clones = new WorkersClones(git);
    private FixtureRepository clone;
    private Path objects;
    private WorkersCopy copy;

    @BeforeEach
    void cloneAProject() throws IOException {
        clone = FixtureRepository.initialise(Files.createDirectories(directory.resolve("upstream"))).write("README.md", "A lamp.\n").commit("Start")
                .clonedInto(directory.resolve("clone"));
        objects = directory.resolve("work/objects/harness.git");
        copy = new WorkersCopy(clone.root(), directory.resolve("work/copies/harness/fit-lamp"), new TaskId("fit-lamp"), BRANCH);
    }

    @Test
    void makesARepositoryOfItsOwnThatBorrowsAndFetchesTheProjectsObjects() throws IOException {
        clones.cloneFrom(objects, copy, "origin/main");

        FixtureRepository made = FixtureRepository.at(copy.directory());
        assertThat(copy.directory().resolve(".git")).isDirectory();
        assertThat(copy.directory().resolve("README.md")).hasContent("A lamp.");
        assertThat(made.run("branch", "--show-current").strip()).isEqualTo(BRANCH.toString());
        assertThat(made.run("remote", "get-url", "origin").strip()).isEqualTo(objects.toString());
        assertThat(clones.borrowsFrom(objects, copy.directory())).isTrue();
        assertThat(clones.borrowsFrom(objects, clone.root())).isFalse();
        assertThat(clone.run("worktree", "list", "--porcelain")).doesNotContain(copy.directory().toString());
    }

    @Test
    void carriesTheSettingsOfTheProjectButNotThoseOfItsOneRepository() throws IOException {
        clone.configure("user.email", "someone@example.org").configure("core.autocrlf", "input").configure("core.hooksPath", "/elsewhere")
                .configure("branch.main.description", "the base");

        clones.cloneFrom(objects, copy, "origin/main");

        FixtureRepository made = FixtureRepository.at(copy.directory());
        assertThat(made.run("config", "--local", "--list")).contains("user.email=someone@example.org", "core.autocrlf=input")
                .doesNotContain("/elsewhere", "branch.main.description");
    }

    @Test
    void carriesNoLoginOfTheProjectIntoTheCopyAndForgetsEachOneItFindsThere() throws IOException {
        String header = "http." + FORGE + ".extraHeader";
        String rewritten = "url.https://someone:secret@forge.example.org/.insteadOf";
        clone.configure("credential.helper", "store").configure("credential.https://forge.example.org.helper", "!answer-a-token")
                .configure(header, "Authorization: Bearer secret").configure(rewritten, "https://forge.example.org/");

        clones.cloneFrom(objects, copy, "origin/main");

        FixtureRepository made = FixtureRepository.at(copy.directory());
        assertThat(made.run("config", "--local", "--list")).doesNotContainIgnoringCase("credential.", "extraheader", "secret");

        made.configure("credential.https://forge.example.org.helper", "!answer-a-token").configure(header, "Authorization: Bearer secret")
                .configure(rewritten, "https://forge.example.org/");
        clones.readTheForgeThroughTheCore(objects, copy, FORGE);

        assertThat(made.run("config", "--local", "--list").lines().filter(setting -> setting.startsWith("credential."))).containsExactly("credential.helper=");
        assertThat(made.run("config", "--local", "--list")).doesNotContainIgnoringCase("extraheader", "secret");
        assertThat(made.run("remote", "get-url", "origin").strip()).isEqualTo(objects.toString());
        assertThat(made.run("remote", "get-url", "--push", "origin").strip()).isEqualTo(FORGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"core.askPass", "core.sshCommand", "http.cookieFile", "http.https://forge.example.org.cookieFile", "http.sslCert",
        "http.https://forge.example.org.sslKey", "lfs.url", "hub.oauthtoken", "gitlab.token"})
    void leavesEveryOtherSettingGitLogsInThroughOutOfACopy(String setting) throws IOException {
        clone.configure(setting, "https://someone:secret@forge.example.org/").configure("user.signingKey", "kept");

        clones.cloneFrom(objects, copy, "origin/main");

        FixtureRepository made = FixtureRepository.at(copy.directory());
        assertThat(made.run("config", "--local", "--list")).doesNotContain("secret").contains("user.signingkey=kept");

        made.configure(setting, "https://someone:secret@forge.example.org/");
        clones.readTheForgeThroughTheCore(objects, copy, FORGE);

        assertThat(made.run("config", "--local", "--list")).doesNotContain("secret").contains("user.signingkey=kept");
    }

    @ParameterizedTest
    @CsvSource({
        "lfs.https://someone:secret@forge.example.org/team/harness.git/info/lfs.locksverify, false",
        "http.https://someone:secret@forge.example.org/.sslVerify, true",
        "http.https://secret@forge.example.org/.proxy, http://proxy.example.org",
        "http.proxy, http://someone:secret@proxy.example.org",
        "alias.mirror, '!git push HTTPS://someone:secret@forge.example.org/team/harness.git'",
        "some-tool.address, https://someone:secret@forge.example.org/team"})
    void leavesASettingOutOfACopyWhereverItsNameOrValueHoldsAnAddressWithALogin(String setting, String value) throws IOException {
        clone.configure(setting, value).configure("http.https://forge.example.org/.sslVerify", "true").configure("lfs.url", "https://forge.example.org/lfs");

        clones.cloneFrom(objects, copy, "origin/main");

        FixtureRepository made = FixtureRepository.at(copy.directory());
        assertThat(made.run("config", "--local", "--list")).doesNotContain("secret")
                .contains("http.https://forge.example.org/.sslverify=true", "lfs.url=https://forge.example.org/lfs");

        made.configure(setting, value);
        clones.readTheForgeThroughTheCore(objects, copy, FORGE);

        assertThat(made.run("config", "--local", "--list")).doesNotContain("secret")
                .contains("http.https://forge.example.org/.sslverify=true", "lfs.url=https://forge.example.org/lfs");
    }

    @ParameterizedTest
    @CsvSource({
        "https://someone:secret@forge.example.org/team/harness.git, https://forge.example.org/team/harness.git",
        "https://secret@forge.example.org:8443/team/harness.git, https://forge.example.org:8443/team/harness.git",
        "https://forge.example.org/team/harness.git, https://forge.example.org/team/harness.git",
        "ssh://git@forge.example.org/team/harness.git, ssh://git@forge.example.org/team/harness.git",
        "git@forge.example.org:team/harness.git, git@forge.example.org:team/harness.git"})
    void keepsALoginInTheForgesAddressOutOfACopy(String published, String named) throws IOException {
        clones.cloneFrom(objects, copy, "origin/main");

        clones.readTheForgeThroughTheCore(objects, copy, published);

        FixtureRepository made = FixtureRepository.at(copy.directory());
        assertThat(made.run("config", "--local", "remote.origin.pushurl").strip()).isEqualTo(named);
        assertThat(made.run("config", "--local", "--list")).doesNotContain("secret");
    }

    @Test
    void servesACopyWhatTheProjectsCloneFetchedSince() throws IOException {
        clones.cloneFrom(objects, copy, "origin/main");
        String landed = FixtureRepository.at(directory.resolve("upstream")).write("horn.txt", "brass\n").commit("Fit the horn").head();
        git.fetchOrigin(clone.root());

        clones.bringUpToDate(objects, clone.root());

        FixtureRepository made = FixtureRepository.at(copy.directory());
        made.run("fetch", "--quiet", "origin");
        assertThat(made.run("rev-parse", "origin/main").strip()).isEqualTo(landed);
    }

    @Test
    void startsFromACommitOnlyTheProjectsCloneHolds() throws IOException {
        String own = clone.branch("feature/HRN-3").write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp").head();

        clones.cloneFrom(objects, copy, own);

        assertThat(FixtureRepository.at(copy.directory()).head()).isEqualTo(own);
    }

    @Test
    void preparesARepositoryWithoutFilesForAWorkingTreeThatMovesIn() throws IOException {
        clones.cloneWithoutFilesFrom(objects, copy, "origin/main");

        assertThat(copy.directory().resolve("README.md")).doesNotExist();
        Files.writeString(copy.directory().resolve("README.md"), "A lamp.\n");
        assertThat(FixtureRepository.at(copy.directory()).run("status", "--porcelain")).isBlank();
    }

    @Test
    void replacesWhatAnInterruptedCloneLeft() throws IOException {
        Files.writeString(Files.createDirectories(copy.directory().resolveSibling(".fit-lamp.new")).resolve("half"), "written\n");

        clones.cloneFrom(objects, copy, "origin/main");

        assertThat(copy.directory().resolve("half")).doesNotExist();
        assertThat(copy.directory().resolveSibling(".fit-lamp.new")).doesNotExist();
    }
}
