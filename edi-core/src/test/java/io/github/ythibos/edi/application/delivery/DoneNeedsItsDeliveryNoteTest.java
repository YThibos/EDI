package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.MachineFixture;
import io.github.ythibos.edi.testing.Stages;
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
        writeTheNote("## After the merge\n\n1. Do: Run the simulator script on the test server.\n2. Test: Restart the gateway and check that it answers.\n");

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

    @Test
    void refusesADoneWhoseStepsBreakTheRuleNamingEveryStepItsRuleAndARewriteInOneAnswer() throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3")));
        home.events().record(new StepsAfterLandingListed(new TaskId("hang-lamp"), List.of(WrittenStep.unmarked("Restart the gateway on the test server.")),
                List.of()), Actor.CORE, home.clock().now());
        writeTheNote("""
                ## After the merge

                1. Run the simulator script on the test server.
                2. Do: Run the scripts listed above on the server.
                3. Do: `docs/notes/the-store`
                4. Do: Read docs/notes/the-store.md before the restart.
                5. Do: Follow the checks in [the checks](#checks) on the desktop.
                6. Test: Run the simulator script on the test server.
                7. Do: restart the gateway on the test   server.
                8. Do: Run `edi up` on the desktop so the core loads the new store.
                """);

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContainingAll(
                "step 1 after the merge opens with neither `Test:` nor `Do:`, so write `Do: Run the simulator script on the test server.`",
                "step 2 after the merge points elsewhere with `above`, so name in the step itself what it points at",
                "step 3 after the merge has fewer than 4 words outside code spans and links, so say the act in a sentence",
                "step 4 after the merge names `docs/notes/the-store.md` outside a link, so link to the document with a link that opens",
                "step 5 after the merge links to `#checks`, which no heading of this note has, so link to one of the note's headings, `#after-the-merge`",
                "step 6 after the merge repeats step 1, so drop it",
                "step 7 after the merge repeats the open step `step:hang-lamp:1` of another slice of its ticket, or on an evergreen key another task on that key, so drop it")
                .message().doesNotContain("step 8");
        assertThat(home.eventTypesOf(LAMP)).endsWith("DeliveryRefused");
    }

    @Test
    void acceptsADoneWhoseStepsStandOnTheirOwnWithAChecklistAndNotesApart() throws IOException {
        writeTheNote("""
                ## After the merge

                1. Test: Open each page and check that it follows the dark theme:
                   - the sitrep page;
                   - the board page.
                2. Do: Run `edi up` on the desktop so the core loads the new store.

                ## Good to know after the merge

                - The laptop needs nothing, since the theme ships with the core.
                """);

        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    @Test
    void refusesADoneRepeatingAnOpenStepOfAnotherTaskOnItsEvergreenKey() throws IOException {
        home.writing("config/machine.yaml", MachineFixture.LAPTOP.profile().replace("tooling: SVC-2", "tooling: HRN-3"));
        home.storing(List.of(Stages.retired(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"), TestHome.START)));
        home.events().record(new StepsAfterLandingListed(new TaskId("hang-lamp"), List.of(WrittenStep.unmarked("Restart the gateway on the test server.")),
                List.of()), Actor.CORE, home.clock().now());
        writeTheNote("## After the merge\n\n1. Do: restart the gateway on the test   server.\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining(
                "step 1 after the merge repeats the open step `step:hang-lamp:1` of another slice of its ticket, or on an evergreen key another task on that key");
    }

    private Throwable report() {
        return catchThrowable(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered."));
    }

    private Path noteFile() {
        return home.workersRoot().taskDirectory(LAMP).resolve("report.md");
    }

    private void writeTheNote(String note) throws IOException {
        Files.createDirectories(noteFile().getParent());
        Files.writeString(noteFile(), note);
    }
}
