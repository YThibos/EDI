package io.github.ythibos.edi.adapter.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.Refusal;

class TaskDirectoriesTest {

    @TempDir
    private Path directory;

    private EdiHome home;
    private WorkersRoot workersRoot;

    @BeforeEach
    void keepATaskDirectoryInTheHome() throws IOException {
        home = new EdiHome(directory.resolve("home"));
        workersRoot = new WorkersRoot(home, new MachineProfile(home), directory.resolve("work").toString());
        Files.createDirectories(workersRoot.directory());
        Files.writeString(Files.createDirectories(home.taskDirectories().resolve("fit-lamp")).resolve("brief.md"), "Fit the lamp.\n");
    }

    @Test
    void movesTheTaskDirectoriesOnceAndLeavesALinkInTheHome() throws IOException {
        moved();
        moved();

        assertThat(Files.isSymbolicLink(workersRoot.taskDirectories())).isFalse();
        assertThat(workersRoot.taskDirectories().resolve("fit-lamp/brief.md")).hasContent("Fit the lamp.");
        assertThat(Files.readSymbolicLink(home.taskDirectories())).isEqualTo(workersRoot.taskDirectories());
        assertThat(home.taskDirectories().resolve("fit-lamp/brief.md")).hasContent("Fit the lamp.");
    }

    @Test
    void keepsWhatTheLinksInATaskDirectoryNameAfterTheMove() throws IOException {
        Path archived = Files.createDirectories(home.root().resolve("data/archive/fit-lamp"));
        Files.writeString(archived.resolve("notes.md"), "Older notes.\n");
        Files.createSymbolicLink(home.taskDirectories().resolve("fit-lamp/older"), Path.of("../../archive/fit-lamp"));
        Files.createSymbolicLink(home.taskDirectories().resolve("fit-lamp/latest.md"), Path.of("brief.md"));

        moved();

        assertThat(workersRoot.taskDirectories().resolve("fit-lamp/older/notes.md")).hasContent("Older notes.");
        assertThat(Files.readSymbolicLink(workersRoot.taskDirectories().resolve("fit-lamp/latest.md"))).isEqualTo(Path.of("brief.md"));
    }

    @Test
    void startsAFreshHomeWithAnEmptyDirectoryAndItsLink() throws IOException {
        EdiHome fresh = new EdiHome(directory.resolve("fresh"));
        WorkersRoot root = new WorkersRoot(fresh, new MachineProfile(fresh));

        new TaskDirectories(fresh, root).moveToTheWorkersRoot();

        assertThat(root.directory()).isEqualTo(directory.resolve("fresh-work"));
        assertThat(root.taskDirectories()).isEmptyDirectory();
        assertThat(Files.readSymbolicLink(fresh.taskDirectories())).isEqualTo(root.taskDirectories());
    }

    @Test
    void takesThemAlongWhenTheMachineProfileNamesAnotherPlace() throws IOException {
        moved();
        WorkersRoot elsewhere = new WorkersRoot(home, new MachineProfile(home), directory.resolve("elsewhere").toString());
        Files.createDirectories(elsewhere.directory());
        TaskDirectories directories = new TaskDirectories(home, elsewhere);

        assertThat(directories.formerCopies()).containsExactly(workersRoot.copies());
        directories.moveToTheWorkersRoot();

        assertThat(elsewhere.taskDirectories().resolve("fit-lamp/brief.md")).hasContent("Fit the lamp.");
        assertThat(workersRoot.taskDirectories()).doesNotExist();
        assertThat(Files.readSymbolicLink(home.taskDirectories())).isEqualTo(elsewhere.taskDirectories());
        assertThat(directories.formerCopies()).isEmpty();
    }

    @Test
    void refusesToChooseBetweenTwoPlacesThatBothHoldTaskDirectories() throws IOException {
        Files.createDirectories(workersRoot.taskDirectories().resolve("tune-horn"));

        assertThatThrownBy(this::moved).isInstanceOf(Refusal.class).hasMessage("Both " + home.taskDirectories() + " and " + workersRoot.taskDirectories()
                + " hold task directories, and I cannot tell which are current; keep the ones you need in " + workersRoot.taskDirectories()
                + ", move the other directory away and start the core again.");
        assertThat(home.taskDirectories().resolve("fit-lamp/brief.md")).hasContent("Fit the lamp.");
    }

    @Test
    void copiesATreeWithItsLinksAndPermissions() throws IOException {
        Path script = Files.writeString(home.taskDirectories().resolve("fit-lamp/run.sh"), "#!/bin/sh\n");
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-x---"));
        Files.createSymbolicLink(home.taskDirectories().resolve("fit-lamp/latest.md"), Path.of("brief.md"));

        FileTrees.copy(home.taskDirectories(), directory.resolve("copied"));

        assertThat(directory.resolve("copied/fit-lamp/brief.md")).hasContent("Fit the lamp.");
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(directory.resolve("copied/fit-lamp/run.sh")))).isEqualTo("rwxr-x---");
        assertThat(Files.readSymbolicLink(directory.resolve("copied/fit-lamp/latest.md"))).isEqualTo(Path.of("brief.md"));
    }

    private void moved() {
        new TaskDirectories(home, workersRoot).moveToTheWorkersRoot();
    }
}
