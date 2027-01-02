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
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.MachineFixture;
import io.github.ythibos.edi.testing.Stages;
import io.github.ythibos.edi.testing.StepExamples;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class DoneNeedsItsDeliveryNoteTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final String MISSING_SECTION = "This done is accepted once its claims hold: the delivery note %s has no `## After the merge` section"
            + " holding one numbered step per line, or the single line `Nothing.`; the delivery note %1$s has no `## Added beyond the item` section"
            + " holding the single line `Nothing.`, or one line `- D<n>: <what a person sees or uses>` per addition that names the answered decision"
            + " allowing it.";
    private static final String NOTHING_AFTER_THE_MERGE = "## After the merge\n\nNothing.\n";
    private static final String NOTHING_ADDED = "\n## Added beyond the item\n\nNothing.\n";
    private static final String WHERE_AND_UNDO = "   - Where: the test server\n   - Undo: run the script again with `--undo`\n";
    private static final String PROVEN = "\n## Proven before the merge\n\n- The gateway answers twice - GatewayTest - green in the request's CI run\n";
    private static final String ADDITIONS = "the `## Added beyond the item` section of the delivery note %s ";
    private static final TaskId HOOK = new TaskId("hang-lamp");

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
        writeTheNote("## After the merge\n\n1. Word (server): Run the simulator script on the test server.\n" + WHERE_AND_UNDO + "2. Look (looks): Restart the gateway and check that it answers.\n"
                + PROVEN + NOTHING_ADDED);

        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    @Test
    void acceptsADoneWhoseNoteSaysNothingFollowsTheMerge() throws IOException {
        writeTheNote(NOTHING_AFTER_THE_MERGE + NOTHING_ADDED);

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
                List.of(), List.of()), Actor.CORE, home.clock().now());
        writeTheNote("""
                ## After the merge

                1. Run the simulator script on the test server.
                2. Word (server): Run the scripts listed above on the server.
                3. Word (server): `docs/notes/the-store`
                4. Word (server): Read docs/notes/the-store.md before the restart.
                5. Word (server): Follow the checks in [the checks](#checks) on the desktop.
                6. Look (looks): Run the simulator script on the test server.
                7. Word (server): restart the gateway on the test   server.
                8. Word (server): Run `harbour load` on the desktop so the core loads the new store.
                   - Where: the desktop
                   - Undo: run `harbour load --previous`
                """);

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContainingAll(
                "step 1 after the merge does not say whom it needs, so write `Look (signed in): Run the simulator script on the test server.`",
                "step 2 after the merge points elsewhere with `above`, so name in the step itself what it points at",
                "step 3 after the merge has fewer than 4 words outside code spans and links, so say the act in a sentence",
                "step 4 after the merge names `docs/notes/the-store.md` outside a link, so link to the document with a link that opens",
                "step 5 after the merge links to `#checks`, which no heading of this note has, so link to one of the note's headings, `#after-the-merge`",
                "step 6 after the merge repeats step 1, so drop it",
                "step 7 after the merge repeats the open step `step:hang-lamp:1` of another ship of its ticket, or on an evergreen key another task on that key, so drop it",
                "step 2 leaves out `Where:` and `Undo:`, step 3 leaves out `Where:` and `Undo:`")
                .message().doesNotContain("step 8");
        assertThat(home.eventTypesOf(LAMP)).endsWith("DeliveryRefused");
    }

    @Test
    void acceptsADoneWhoseStepsStandOnTheirOwnWithAChecklistAndNotesApart() throws IOException {
        writeTheNote("""
                ## After the merge

                1. Look (looks): Open each page and check that it follows the dark theme:
                   - the sitrep page;
                   - the board page.
                2. Word (server): Run `harbour load` on the desktop so the core loads the new store.
                   - Where: the desktop
                   - Undo: run `harbour load --previous`

                ## Good to know after the merge

                - The laptop needs nothing, since the theme ships with the core.
                """ + PROVEN + NOTHING_ADDED);

        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    @Test
    void refusesADoneRepeatingAnOpenStepOfAnotherTaskOnItsEvergreenKey() throws IOException {
        home.writing("config/machine.yaml", MachineFixture.LAPTOP.profile().replace("tooling: SVC-2", "tooling: HRN-3"));
        home.storing(List.of(Stages.retired(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3"), TestHome.START)));
        home.events().record(new StepsAfterLandingListed(new TaskId("hang-lamp"), List.of(WrittenStep.unmarked("Restart the gateway on the test server.")),
                List.of(), List.of()), Actor.CORE, home.clock().now());
        writeTheNote("## After the merge\n\n1. Word (server): restart the gateway on the test   server.\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining(
                "step 1 after the merge repeats the open step `step:hang-lamp:1` of another ship of its ticket, or on an evergreen key another task on that key");
    }

    @Test
    void refusesADoneWhoseNoteDoesNotSayWhatItAddedBeyondTheItemNamingTheSectionAndItsForm() throws IOException {
        writeTheNote(NOTHING_AFTER_THE_MERGE);

        assertThat(report()).isInstanceOf(Refusal.class).hasMessage("This done is accepted once its claims hold: the delivery note " + noteFile()
                + " has no `## Added beyond the item` section holding the single line `Nothing.`, or one line `- D<n>: <what a person sees or uses>`"
                + " per addition that names the answered decision allowing it.");
        assertThat(home.eventTypesOf(LAMP)).endsWith("DeliveryRefused");
    }

    @Test
    void refusesADoneWhoseAdditionsSectionIsEmpty() throws IOException {
        writeTheNote(NOTHING_AFTER_THE_MERGE + "\n## Added beyond the item\n\n## What changed\n\n- The lamp is fitted.\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining(ADDITIONS.formatted(noteFile()) + "is empty, so write in it the single line"
                + " `Nothing.`, or one line `- D<n>: <what a person sees or uses>` per addition");
    }

    @Test
    void refusesADoneWhoseAdditionsSectionHoldsALineOfAnotherFormNamingTheLineAndTheForm() throws IOException {
        DecisionNumber dimmer = answeredOn(LAMP);
        writeTheNote(NOTHING_AFTER_THE_MERGE + "\n## Added beyond the item\n\n- A dimmer on the hall switch, as " + dimmer + " allowed.\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining(ADDITIONS.formatted(noteFile()) + "holds the line `- A dimmer on the hall"
                + " switch, as " + dimmer + " allowed.`, which is neither the single line `Nothing.` nor a line `- D<n>: <what a person sees or uses>`");
    }

    @Test
    void refusesADoneNamingADecisionThatIsNoAnsweredDecisionOfItsTaskNamingEachLine() throws IOException {
        DecisionNumber open = raisedOn(LAMP);
        home.storing(List.of(WorkerFixtures.queuedShip(HOOK.value(), "harness", "HRN-4")));
        DecisionNumber another = answeredOn(HOOK);
        writeTheNote(NOTHING_AFTER_THE_MERGE + "\n## Added beyond the item\n\n- " + open + ": a dimmer on the hall switch\n- " + another
                + ": a brass hook under the lamp\n- D999: a second bulb\n");

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContainingAll(
                ADDITIONS.formatted(noteFile()) + "holds the line `- " + open + ": a dimmer on the hall switch`, whose " + open + " is no answered"
                        + " decision of this task, while a line `- D<n>: <what a person sees or uses>` names one; an addition whose question is still"
                        + " open stays out of the change and out of the section",
                "holds the line `- " + another + ": a brass hook under the lamp`, whose " + another + " is no answered decision of this task",
                "holds the line `- D999: a second bulb`, whose D999 is no answered decision of this task");
    }

    @Test
    void acceptsADoneWhoseAdditionsEachNameAnAnsweredDecisionOfItsTask() throws IOException {
        DecisionNumber dimmer = answeredOn(LAMP);
        DecisionNumber colour = answeredOn(LAMP);
        writeTheNote(NOTHING_AFTER_THE_MERGE + "\n## Added beyond the item\n\n- " + dimmer + ": a dimmer on the hall switch\n* " + colour
                + ": the lamp's colour in the hall page\n");

        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    @Test
    void acceptsADoneThatAddedNothingWhileTheQuestionAboutAnAdditionIsStillOpen() throws IOException {
        raisedOn(LAMP);
        writeTheNote(NOTHING_AFTER_THE_MERGE + NOTHING_ADDED);

        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    @Test
    void refusesALookWithoutAnythingProvenBeforeTheMerge() throws IOException {
        writeTheNote("## After the merge\n\n1. " + StepExamples.PASSING.getFirst() + "\n" + NOTHING_ADDED);

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining("lists nothing under `## Proven before the merge`");
    }

    @Test
    void refusesAnOpenStopOfAnotherSliceLeftOutWithoutAReasonUntilItIsKeptOrExplained() throws IOException {
        listTheStopsOfTheHook();
        writeTheNote("## After the merge\n\n1. Look (looks): See the hook hold the lamp.\n" + PROVEN + NOTHING_ADDED);

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining("the note leaves out the open stop `step:hang-lamp:2` of the ticket's walk-through,"
                + " \"Test: See the old hook.\", without a reason").hasMessageNotContaining("step:hang-lamp:1");

        writeTheNote("## After the merge\n\n1. Look (looks): See the hook hold the lamp.\n\n## Stops left out\n\n- `step:hang-lamp:2`: the lamp replaced the old hook\n"
                + PROVEN + NOTHING_ADDED);
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    private void listTheStopsOfTheHook() {
        home.storing(List.of(WorkerFixtures.queuedShip("hang-lamp", "harness", "HRN-3")));
        home.events().record(new StepsAfterLandingListed(HOOK, List.of(new WrittenStep(StepKind.LOOK, "looks", "See the hook hold the lamp.", List.of()),
                new WrittenStep(StepKind.TEST, "See the old hook.", List.of())), List.of(), List.of()), Actor.CORE, home.clock().now());
    }

    @Test
    void refusesAWalkThroughOfTheTicketOverTheLimitOfTheMachineProfileUntilItIsRaised() throws IOException {
        String profile = MachineFixture.LAPTOP.profile();
        home.writing("config/machine.yaml", profile + "\nwalkThrough:\n  mostStops: 1\n");
        writeTheNote("## After the merge\n\n1. " + StepExamples.PASSING.getFirst() + "\n2. " + StepExamples.PASSING.get(1) + "\n" + PROVEN + NOTHING_ADDED);

        assertThat(report()).isInstanceOf(Refusal.class).hasMessageContaining(
                "the ticket's walk-through would hold 2 looks, and it holds 1 at most");

        home.writing("config/machine.yaml", profile + "\nwalkThrough:\n  mostStops: 2\n");
        home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered.");

        assertThat(home.deliveries().of(LAMP)).isPresent();
    }

    private Throwable report() {
        return catchThrowable(() -> home.recordStatus().report(worker.id(), StatusState.DONE, null, null, "Delivered."));
    }

    private Path noteFile() {
        return home.workersRoot().taskDirectory(LAMP).resolve("report.md");
    }

    private DecisionNumber raisedOn(TaskId task) {
        DecisionNumber number = home.decisions().nextNumber();
        home.decisions().save(Decision.raised(number, task, Cards.card("Add a dimmer to the lamp?"), home.clock().now()));
        return number;
    }

    private DecisionNumber answeredOn(TaskId task) {
        DecisionNumber number = raisedOn(task);
        CaptainAnswer answer = new CaptainAnswer("A", new OptionKey('A'), "", home.clock().now(), AnswerChannel.CHAT);
        home.decisions().save(home.decisions().get(number).answered(answer));
        return number;
    }

    private void writeTheNote(String note) throws IOException {
        Files.createDirectories(noteFile().getParent());
        Files.writeString(noteFile(), note);
    }
}
