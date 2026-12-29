package io.github.ythibos.edi.application.statusline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.branch.CheckedOutBranch;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class BranchesOnTheStatusLineTest {

    @TempDir
    private Path directory;

    private TestHome home;
    private BranchesOnTheStatusLine branches;

    @BeforeEach
    void createTheHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        branches = new BranchesOnTheStatusLine(home.git(), home.workersCopies(), home.workersRoot());
    }

    @Test
    void namesTheBranchOfACopyFromAnyDirectoryInItWithoutMarkingItsChanges() throws IOException {
        WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
        Path copy = home.workersRoot().copyOf(new ProjectName("harness"), new TaskId("fit-lamp"));
        Path inside = Files.createDirectories(copy.resolve("src/main"));
        Files.writeString(inside.resolve("lamp.txt"), "brass\n");

        assertThat(branches.at(copy)).contains(new CheckedOutBranch("feature/HRN-3", false));
        assertThat(branches.at(inside)).contains(new CheckedOutBranch("feature/HRN-3", false));
    }

    @Test
    void namesNoBranchAboveACopy() throws IOException {
        assertThat(branches.at(Files.createDirectories(home.workersRoot().copies().resolve("harness")))).isEmpty();
    }

    @Test
    void marksTheChangesOfARepositoryElsewhere() throws IOException {
        FixtureRepository repository = FixtureRepository.at(home.registry().entryOf(new ProjectName("harness")).projectClone()).write("notes.txt", "open\n");

        assertThat(branches.at(repository.root())).contains(new CheckedOutBranch("main", true));
    }
}
