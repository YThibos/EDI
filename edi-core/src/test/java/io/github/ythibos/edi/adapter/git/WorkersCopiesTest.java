package io.github.ythibos.edi.adapter.git;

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

import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.FixtureRepository;

@Tag("adapter")
class WorkersCopiesTest {

    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");

    @TempDir
    private Path directory;

    private final Git git = new Git(new ExternalPrograms());
    private final WorkersCopies copies = new WorkersCopies(git);
    private FixtureRepository clone;
    private FixtureRepository worked;
    private WorkersCopy copy;

    @BeforeEach
    void makeACopy() throws IOException {
        clone = FixtureRepository.initialise(Files.createDirectories(directory.resolve("upstream"))).write("README.md", "A lamp.\n").write(".gitignore", "target/\n")
                .commit("Start").clonedInto(directory.resolve("clone"));
        copy = new WorkersCopy(clone.root(), directory.resolve("work/copies/harness/fit-lamp"), new TaskId("fit-lamp"), BRANCH);
        new WorkersClones(git).cloneFrom(directory.resolve("work/objects/harness.git"), copy, "origin/main");
        worked = FixtureRepository.at(copy.directory());
    }

    @Test
    void readsTheHeadAndTheBranchesOfACopyIntoTheClone() throws IOException {
        String head = worked.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp").head();

        assertThat(copies.headOf(copy)).isEqualTo(head);

        assertThat(copies.lastReadBranchOf(copy)).contains(head);
        assertThat(clone.run("show", head + ":lamp.txt")).isEqualTo("brass\n");
        assertThat(clone.run("branch", "--list", "--all")).doesNotContain("feature/HRN-3");
    }

    @Test
    void readsACommitByItsHashThatNoBranchHolds() throws IOException {
        String left = worked.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp").head();
        worked.run("reset", "--quiet", "--hard", "HEAD~1");

        copies.bringOver(copy, left);

        assertThat(clone.run("show", left + ":lamp.txt")).isEqualTo("brass\n");
    }

    @Test
    void listsUncommittedDeletedAndNewPathsAndLeavesTheCopyAsItWas() throws IOException {
        worked.write("lamp.txt", "brass\n").write("horn.txt", "steel\n").commit("HRN-3 Fit the lamp");
        worked.write("lamp.txt", "copper\n").write("notes/new.txt", "new\n").write("target/built.txt", "built\n");
        Files.delete(copy.directory().resolve("horn.txt"));
        Files.createSymbolicLink(copy.directory().resolve("link"), Path.of("/etc/hostname"));
        FixtureRepository.initialise(Files.createDirectories(copy.directory().resolve("nested"))).write("a.txt", "a\n").commit("Start");
        byte[] index = Files.readAllBytes(copy.directory().resolve(".git/index"));

        UncommittedWork uncommitted = copies.uncommittedWorkIn(copy, copies.headOf(copy));

        assertThat(uncommitted.paths()).containsExactly("horn.txt", "lamp.txt", "link", "notes/new.txt");
        assertThat(uncommitted.nestedRepositories()).containsExactly("nested/");
        assertThat(Files.readAllBytes(copy.directory().resolve(".git/index"))).isEqualTo(index);
    }

    @Test
    void findsNothingUncommittedInACleanCopy() {
        assertThat(copies.uncommittedWorkIn(copy, copies.headOf(copy)).isNone()).isTrue();
    }

    @Test
    void refusesToReadACopyWhoseRepositoryPointsElsewhere() throws IOException {
        Path elsewhere = directory.resolve("elsewhere.git");
        Files.move(copy.directory().resolve(".git"), elsewhere);
        Files.createSymbolicLink(copy.directory().resolve(".git"), elsewhere);
        assertThatThrownBy(() -> copies.headOf(copy)).isInstanceOf(Refusal.class)
                .hasMessage(copy.directory() + " no longer holds a repository of its own, so I read no commit from it.");

        Files.delete(copy.directory().resolve(".git"));
        Files.move(elsewhere, copy.directory().resolve(".git"));
        Files.move(copy.directory().resolve(".git/refs"), directory.resolve("refs"));
        Files.createSymbolicLink(copy.directory().resolve(".git/refs"), directory.resolve("refs"));
        assertThatThrownBy(() -> copies.headOf(copy)).isInstanceOf(Refusal.class);
    }

    @Test
    void deletesACopyAndForgetsWhatItReadOfIt() throws IOException {
        copies.headOf(copy);
        Path left = Files.createDirectories(clone.root().resolve(".git/edi-snapshots/fit-lamp/snapshot-1/files"));

        copies.delete(copy);
        copies.forget(copy);

        assertThat(copies.isLeft(copy)).isFalse();
        assertThat(clone.run("for-each-ref", "refs/edi")).isBlank();
        assertThat(left).doesNotExist();
    }

    @Test
    void keepsEveryStashOfACopyInTheCloneAfterTheCopyIsGone() throws IOException {
        worked.write("README.md", "A brass lamp.\n").run("stash", "push", "--quiet");
        worked.write("README.md", "A steel lamp.\n").run("stash", "push", "--quiet");
        List<String> stashes = worked.run("stash", "list", "--format=%H").lines().toList();

        copies.keepTheStashesOf(copy);
        copies.delete(copy);
        copies.forget(copy);

        assertThat(stashes).hasSize(2);
        assertThat(clone.run("for-each-ref", "--format=%(objectname)", "refs/edi/copies/fit-lamp/kept-stashes").lines()).containsExactlyInAnyOrderElementsOf(stashes);
        assertThat(clone.run("show", stashes.getLast() + ":README.md")).isEqualTo("A brass lamp.\n");
    }
}
