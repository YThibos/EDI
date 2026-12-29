package io.github.ythibos.edi.adapter.git;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
    void makesARepositoryOfItsOwnThatBorrowsTheProjectsObjectsAndPushesToTheForge() throws IOException {
        clone.run("remote", "set-url", "origin", FORGE);

        clones.cloneFrom(objects, copy, "origin/main");

        FixtureRepository made = FixtureRepository.at(copy.directory());
        assertThat(copy.directory().resolve(".git")).isDirectory();
        assertThat(copy.directory().resolve("README.md")).hasContent("A lamp.");
        assertThat(made.run("branch", "--show-current").strip()).isEqualTo(BRANCH.toString());
        assertThat(made.run("remote", "get-url", "--push", "origin").strip()).isEqualTo(FORGE);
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
