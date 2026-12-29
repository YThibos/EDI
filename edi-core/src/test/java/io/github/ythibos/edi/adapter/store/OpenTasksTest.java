package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.Stages;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class OpenTasksTest {

    @TempDir
    private Path directory;

    @Test
    void readsTheTasksThatAreNotClosedWithoutChangingTheStore() throws IOException {
        TestHome home = TestHome.in(directory).storing(List.of(WorkerFixtures.queuedShip("tune-horn", "harness", "HRN-4"),
                WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), Stages.retired(WorkerFixtures.queuedShip("paint-hull", "harness", "HRN-5"), TestHome.START)));

        assertThat(OpenTasks.in(home.home().store())).containsExactly(new TaskId("fit-lamp"), new TaskId("tune-horn"));
    }

    @Test
    void readsNoneWithoutAStoreOrBeforeItsFirstMigration() throws IOException {
        Path empty = Files.createFile(directory.resolve("empty.db"));

        assertThat(OpenTasks.in(directory.resolve("absent.db"))).isEmpty();
        assertThat(directory.resolve("absent.db")).doesNotExist();
        assertThat(OpenTasks.in(empty)).isEmpty();
    }
}
