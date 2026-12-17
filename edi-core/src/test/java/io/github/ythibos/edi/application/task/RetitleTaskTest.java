package io.github.ythibos.edi.application.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.Stages;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

class RetitleTaskTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void storeAQueuedShip() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
    }

    @Test
    void givesAQueuedTaskItsNewTitleAndRecordsWhoGaveIt() {
        home.retitleTask().retitle(TaskReference.parse("fit-lamp"), "  Fit the brass lamp ", Actor.PRIMARY);

        assertThat(home.tasks().get(LAMP).intake().title()).isEqualTo("Fit the brass lamp");
        assertThat(home.eventTypesOf(LAMP)).containsExactly("TaskRetitled");
    }

    @Test
    void refusesATitleCarryingInternalVocabularyAndKeepsTheOldOne() {
        assertThatThrownBy(() -> home.retitleTask().retitle(TaskReference.parse("fit-lamp"), "Fit the lamp as D12 settled", Actor.PRIMARY))
                .isInstanceOf(Refusal.class)
                .hasMessageStartingWith("A task's title becomes the comment of the worklogs booked on its ticket, and in it \"D12\" is an internal decision or question code");
        assertThat(home.tasks().get(LAMP).intake().title()).isEqualTo("Work on fit-lamp");
        assertThat(home.eventTypesOf(LAMP)).isEmpty();
    }

    @Test
    void refusesANewTitleOnceTheTaskIsDispatched() {
        home.tasks().update(Stages.working(home.tasks().get(LAMP)));

        assertThatThrownBy(() -> home.retitleTask().retitle(TaskReference.parse("fit-lamp"), "Fit the brass lamp", Actor.PRIMARY))
                .isInstanceOf(Refusal.class)
                .hasMessage("fit-lamp is working, and only a task not yet dispatched takes a new title.");
    }
}
