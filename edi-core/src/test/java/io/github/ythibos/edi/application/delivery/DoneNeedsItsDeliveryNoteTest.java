package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class DoneNeedsItsDeliveryNoteTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final String MISSING_SECTION = "This done is accepted once its claims hold: the delivery note %s has no `## After the merge` section"
            + " holding one numbered step per line, or the single line `Nothing.`.";

    @TempDir
    private Path directory;

    private TestHome home;
    private Worker worker;

    @BeforeEach
    void deliverTheLampAsADraftWithoutAnyNote() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory).requiringDeliveryNotes();
        DispatchOutcome dispatched = DeliveryFixtures.dispatched(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"));
        DeliveryFixtures.committedIn(dispatched, "lamp.txt", "brass\n", "HRN-3 Fit the lamp");
        worker = dispatched.launched().worker();
        WorkerFixtures.opensTheDraftOf(home, worker);
    }

    @Test
    void refusesADoneWhoseDeliveryNoteDoesNotExistNamingTheHeading() {
        assertThat(report()).isInstanceOf(Refusal.class).hasMessage(MISSING_SECTION.formatted(noteFile()));
        assertThat(home.eventTypesOf(LAMP)).endsWith("DeliveryRefused");
    }

    @Test
    void refusesADoneWhoseDeliveryNoteLacksTheSection() throws IOException {
        writeTheNote("# Delivery note\n\n## What changed\n\n- The lamp is fitted.\n\nworked: 2026-12-03T09:00 -> 2026-12-03T09:30 = 0h30m\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessage(MISSING_SECTION.formatted(noteFile()));
    }

    @Test
    void acceptsADoneWhoseNoteNumbersItsStepsAfterTheMerge() throws IOException {
        writeTheNote("## After the merge\n\n1. Run the simulator script on the test server.\n2. Restart the gateway.\n");

        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    @Test
    void acceptsADoneWhoseNoteSaysNothingFollowsTheMerge() throws IOException {
        writeTheNote("## After the merge\n\nNothing.\n");

        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    @Test
    void refusesADoneWhoseSectionHoldsALeadInLineNamingThatLine() throws IOException {
        writeTheNote("## After the merge\n\nThese follow the merge:\n\n1. Restart the gateway.\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining("holds the line `These follow the merge:`")
                .hasMessageContaining("neither a numbered step nor the single line `Nothing.`");
    }

    @Test
    void refusesADoneWhoseSectionSaysNoneInsteadOfNothing() throws IOException {
        writeTheNote("## After the merge\n\nNone.\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining("holds the line `None.`");
    }

    private Throwable report() {
        return catchThrowable(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered."));
    }

    private Path noteFile() {
        return home.home().taskDirectory(LAMP).resolve("report.md");
    }

    private void writeTheNote(String note) throws IOException {
        Files.createDirectories(noteFile().getParent());
        Files.writeString(noteFile(), note);
    }
}
