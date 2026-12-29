package io.github.ythibos.edi.application.fleet;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.TestHome;

class TaskFilesTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private Path taskDirectory;
    private TaskFiles files;

    @BeforeEach
    void openAHomeWithATaskDirectory() throws IOException {
        EdiHome home = new EdiHome(directory.resolve("home"));
        WorkersRoot workersRoot = TestHome.workersRootIn(home);
        taskDirectory = Files.createDirectories(workersRoot.taskDirectory(LAMP));
        Files.writeString(Files.createDirectories(taskDirectory.resolve("evidence")).resolve("lamp.txt"), "lit\n");
        files = new TaskFiles(home, workersRoot);
    }

    @Test
    void findsAFileOfTheTasksDirectory() {
        assertThat(files.fileOf(LAMP, "evidence/lamp.txt")).contains(taskDirectory.resolve("evidence/lamp.txt").toAbsolutePath());
        assertThat(files.fileOf(LAMP, "evidence/./../evidence/lamp.txt")).contains(taskDirectory.resolve("evidence/lamp.txt").toAbsolutePath());
    }

    @Test
    void refusesAPathThatLeavesTheTasksDirectory() {
        assertThat(files.fileOf(LAMP, "../other-task/report.md")).isEmpty();
        assertThat(files.fileOf(LAMP, "evidence/../../../config/machine.yaml")).isEmpty();
        assertThat(files.fileOf(LAMP, "/srv/secrets/keys.txt")).isEmpty();
        assertThat(files.fileOf(LAMP, "")).isEmpty();
    }

    @Test
    void refusesALinkInTheTasksDirectoryThatLeadsOutOfIt() throws IOException {
        Path outside = Files.writeString(directory.resolve("outside.txt"), "private\n");
        Files.createSymbolicLink(taskDirectory.resolve("shortcut.txt"), outside);

        assertThat(files.fileOf(LAMP, "shortcut.txt")).isEmpty();
    }

    @Test
    void namesThePathInTheTasksDirectoryOfAPathOnTheMachine() {
        assertThat(files.pathInTheDirectoryOf(LAMP, taskDirectory.resolve("evidence/lamp.txt").toAbsolutePath())).contains("evidence/lamp.txt");
        assertThat(files.pathInTheDirectoryOf(LAMP, directory.resolve("outside.txt").toAbsolutePath())).isEmpty();
    }
}
