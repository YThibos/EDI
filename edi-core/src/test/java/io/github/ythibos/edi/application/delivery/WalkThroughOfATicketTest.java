package io.github.ythibos.edi.application.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StageChanged;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.task.StageChange;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.console.ConsoleSitrep;
import io.github.ythibos.edi.web.console.ConsoleSitrep.StepCheckShown;

@Tag("adapter")
class WalkThroughOfATicketTest {

    private static final MergeRequestAddress REQUEST = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);
    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId BELL = new TaskId("hang-bell");
    private static final TaskId GATE = new TaskId("oil-gate");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void startThreeSlicesOfOneTicket() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(LAMP, BELL, GATE).stream().map(slice -> WorkerFixtures.queuedShip(slice.value(), "harness", "HRN-3")).toList());
        List.of(LAMP, BELL, GATE).forEach(slice -> home.putAt(slice, TaskStage.WORKING));
    }

    @Test
    void endsATicketOfFourteenLooksFromThreeSlicesAsOneEntryOfSevenStops() throws IOException {
        merges(LAMP, looks("lamp", 1, 5), "");
        merges(BELL, looks("bell", 1, 5), "");

        assertThat(stopsOf(consoleSitrep().quietTickets())).hasSize(10);

        merges(GATE, looks("lamp", 1, 1) + looks("bell", 1, 2) + looks("gate", 1, 4),
                leftOut(LAMP, 2, 5, "the gate closes over it") + leftOut(BELL, 3, 5, "a test rings the bell"));

        ConsoleSitrep console = consoleSitrep();
        assertThat(console.quietTickets()).isEmpty();
        assertThat(console.mergedDeliveries()).isEmpty();
        assertThat(stopsOf(console.tickets())).extracting(ConsoleSitrep.Step::text).containsExactly("See part 1 of the lamp from the quay.",
                "See part 1 of the bell from the quay.", "See part 2 of the bell from the quay.", "See part 1 of the gate from the quay.",
                "See part 2 of the gate from the quay.", "See part 3 of the gate from the quay.", "See part 4 of the gate from the quay.");
        assertThat(console.tickets()).singleElement().satisfies(ticket -> assertThat(ticket.slices()).hasSize(3)
                .allSatisfy(slice -> assertThat(slice.proven()).singleElement().satisfies(proof -> assertThat(proof.pieces()).extracting(ConsoleSitrep.Piece::text)
                        .containsExactly("The " + slice.task() + " holds - ", "HarbourTest"))));
        assertThat(home.fleetSnapshot().snapshot().waiting().count()).isEqualTo(1);
    }

    @Test
    void keepsAStopNeitherOfTwoSlicesMergedSideBySideAccountsFor() throws IOException {
        merges(LAMP, looks("lamp", 1, 2), "");
        merges(BELL, looks("bell", 1, 1), leftOut(LAMP, 1, 1, "the bell hides it"));
        merges(GATE, looks("lamp", 2, 2), "");

        assertThat(stopsOf(consoleSitrep().tickets())).extracting(ConsoleSitrep.Step::text)
                .containsExactly("See part 1 of the bell from the quay.", "See part 2 of the lamp from the quay.");
    }

    @Test
    void listsAStopTwoSlicesKeepOnlyOnce() throws IOException {
        merges(LAMP, looks("lamp", 1, 1), "");
        merges(BELL, looks("lamp", 1, 1), "");
        merges(GATE, looks("lamp", 1, 1), "");

        assertThat(stopsOf(consoleSitrep().tickets())).extracting(ConsoleSitrep.Step::call).containsExactly("step:oil-gate:1");
    }

    @Test
    void asksNoStopAgainThatTheCaptainTickedSinceTheSliceWasHandedOver() throws IOException {
        merges(LAMP, looks("lamp", 1, 2), "");
        home.clock().advance(Duration.ofHours(1));
        handsOver(BELL);
        home.clock().advance(Duration.ofHours(1));
        home.tickACall().tick(CallKey.parse("step:fit-lamp:1"), Actor.CAPTAIN, "");
        merges(BELL, looks("lamp", 1, 2), "");

        assertThat(home.stepsAfterLanding().open()).extracting(open -> open.written().text()).containsExactly("See part 2 of the lamp from the quay.");
    }

    @Test
    void asksAStopAgainThatASliceWroteAnewAfterTheCaptainTickedIt() throws IOException {
        merges(LAMP, looks("lamp", 1, 1), "");
        home.tickACall().tick(CallKey.parse("step:fit-lamp:1"), Actor.CAPTAIN, "");
        home.clock().advance(Duration.ofHours(1));
        handsOver(BELL);
        merges(BELL, looks("lamp", 1, 1), "");

        assertThat(home.stepsAfterLanding().open()).extracting(open -> open.call().toString()).containsExactly("step:hang-bell:1");
    }

    @Test
    void carriesWhatWasFoundOfAStopOntoTheSliceThatKeepsIt() throws IOException {
        merges(LAMP, looks("lamp", 1, 2), "");
        CallKey.OfAStep first = new CallKey.OfAStep(LAMP, 1);
        home.checkSteps().checked(first, "lamp status", "it burns", "passed", Actor.PRIMARY);
        home.checkSteps().putBack(first, Actor.CAPTAIN);
        home.checkSteps().notChecked(new CallKey.OfAStep(LAMP, 2), "The quay is behind his sign-in.", Actor.PRIMARY);

        merges(BELL, looks("lamp", 1, 2), "");

        assertThat(stopsOf(consoleSitrep().quietTickets())).extracting(ConsoleSitrep.Step::call, step -> step.check().outcome()).containsExactly(
                tuple("step:hang-bell:1", StepCheckShown.PUT_BACK),
                tuple("step:hang-bell:2", StepCheckShown.NOT_CHECKED));
        assertThatThrownBy(() -> home.checkSteps().checked(new CallKey.OfAStep(BELL, 1), "lamp status", "it burns", "passed", Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("only his own tick closes it");
    }

    @Test
    void replacesTheStopsOfTheOtherSlicesAlsoWhenTheNoteListsNoStepOfItsOwn() throws IOException {
        merges(LAMP, looks("lamp", 1, 1), "");
        writeTheNote(BELL, "## After the merge\n\nNothing.\n\n## Stops left out\n\n" + leftOut(LAMP, 1, 1, "the bell replaced the lamp"));
        landsOnTheList(BELL);

        assertThat(home.restarted().stepsAfterLanding().open()).isEmpty();
    }

    @Test
    void refusesTheTickOfAWholeTicketWhoseWalkThroughStillWaitsAndTakesTheTickOfEachStop() throws IOException {
        merges(LAMP, looks("lamp", 1, 2), "");

        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("ticket:HRN-3"), Actor.PRIMARY, "I walked it"))
                .isInstanceOf(Refusal.class).hasMessage("The walk-through of HRN-3 waits while a slice of it is at work, so tick each stop he walked already on its own:"
                        + " step:fit-lamp:1, step:fit-lamp:2.");

        home.tickACall().tick(CallKey.parse("step:fit-lamp:2"), Actor.CAPTAIN, "");

        assertThat(stopsOf(consoleSitrep().quietTickets())).extracting(ConsoleSitrep.Step::done).containsExactly(false, true);
        assertThat(home.fleetSnapshot().snapshot().waiting().isEmpty()).isTrue();
    }

    @Test
    void closesOnlyWhatNeedsTheCaptainsWordWithTheTickOfATicketAtWork() throws IOException {
        merges(LAMP, looks("lamp", 1, 1) + "1. Word (server): Restart the gateway on the test server.\n", "");

        home.tickACall().tick(CallKey.parse("ticket:HRN-3"), Actor.CAPTAIN, "");

        assertThat(home.stepsAfterLanding().open()).extracting(open -> open.call().toString()).containsExactly("step:fit-lamp:1");
    }

    @Test
    void closesOnlyWhatNeedsTheCaptainsWordWithTheTickOfADeliveryWhoseLooksWait() throws IOException {
        merges(LAMP, looks("lamp", 1, 2) + "1. Word (server): Restart the gateway on the test server.\n", "");

        home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.PRIMARY, "I restarted it");

        assertThat(home.stepsAfterLanding().open()).extracting(open -> open.call().toString()).containsExactly("step:fit-lamp:1", "step:fit-lamp:2");
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("steps:fit-lamp"), Actor.PRIMARY, "I walked it"))
                .isInstanceOf(Refusal.class).hasMessageContaining("tick each stop he walked already on its own: step:fit-lamp:1, step:fit-lamp:2.");
        assertThatThrownBy(() -> home.tickACall().tick(CallKey.parse("steps:hang-bell"), Actor.PRIMARY, "I walked it"))
                .isInstanceOf(Refusal.class).hasMessage("hang-bell has no step after the merge waiting on the captain.");
    }

    @Test
    void opensTheLinksOfAKeptStopFromTheSliceThatWroteItHoweverOftenItIsKept() throws IOException {
        String page = Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(LAMP)).resolve("lamp.html"), "<p>the lamp</p>").toString();
        String stop = "1. Look (looks): See the lamp as [the checks](#checks) and [the page](" + page + ") show it.\n";
        merges(LAMP, stop, "");
        merges(BELL, stop, "");
        merges(GATE, stop, "");

        assertThat(stopsOf(consoleSitrep().tickets())).singleElement().satisfies(step -> {
            assertThat(step.call()).isEqualTo("step:oil-gate:1");
            assertThat(step.pieces()).extracting(ConsoleSitrep.Piece::href).contains("/task/fit-lamp/report", "/api/tasks/fit-lamp/files/lamp.html");
        });

        home.checkSteps().checked(new CallKey.OfAStep(GATE, 1), "lamp status", "it burns", "passed", Actor.PRIMARY);

        assertThat(home.checkedForTheCaptain().latestFirst()).singleElement().satisfies(checked -> {
            assertThat(checked.task().id()).isEqualTo(GATE);
            assertThat(checked.writer().id()).isEqualTo(LAMP);
        });
    }

    @Test
    void takesOverAStopAnotherSliceLeftOutSinceTheHandOverWithItsLinksAndWhatWasFoundOfIt() throws IOException {
        String stop = "1. Look (looks): See the lamp as [the checks](#checks) show it.\n";
        merges(LAMP, stop, "");
        CallKey.OfAStep onTheLamp = new CallKey.OfAStep(LAMP, 1);
        home.checkSteps().checked(onTheLamp, "lamp status", "it burns", "passed", Actor.PRIMARY);
        home.checkSteps().putBack(onTheLamp, Actor.CAPTAIN);
        home.clock().advance(Duration.ofHours(1));
        handsOver(GATE);
        home.clock().advance(Duration.ofHours(1));
        merges(BELL, "", leftOut(LAMP, 1, 1, "the bell hides it"));
        merges(GATE, stop, "");

        assertThat(stopsOf(consoleSitrep().tickets())).singleElement().satisfies(step -> {
            assertThat(step.call()).isEqualTo("step:oil-gate:1");
            assertThat(step.check().outcome()).isEqualTo(StepCheckShown.PUT_BACK);
            assertThat(step.pieces()).extracting(ConsoleSitrep.Piece::href).contains("/task/fit-lamp/report");
        });
    }

    private void merges(TaskId slice, String steps, String stopsLeftOut) throws IOException {
        writeTheNote(slice, "## After the merge\n\n" + steps + "\n## Stops left out\n\n" + stopsLeftOut + "\n## Proven before the merge\n\n- The " + slice
                + " holds - `HarbourTest`\n");
        landsOnTheList(slice);
    }

    private void writeTheNote(TaskId slice, String note) throws IOException {
        Path directoryOfTheTask = Files.createDirectories(home.workersRoot().taskDirectory(slice));
        Files.writeString(directoryOfTheTask.resolve("report.md"), note);
    }

    private void landsOnTheList(TaskId slice) {
        home.listStepsOnceMerged().listStepsOf(slice, REQUEST, home.listStepsOnceMerged().factsNamedBy(slice), Actor.CORE, home.clock().now());
        home.putAt(slice, TaskStage.MERGED);
    }

    private void handsOver(TaskId slice) {
        home.events().record(new StageChanged(new StageChange(slice, TaskStage.WORKING, TaskStage.DELIVERED, "done", List.of())), Actor.CORE, home.clock().now());
    }

    private static String looks(String part, int first, int last) {
        return IntStream.rangeClosed(first, last).mapToObj(number -> "1. Look (looks): See part " + number + " of the " + part + " from the quay.\n")
                .collect(Collectors.joining());
    }

    private static String leftOut(TaskId slice, int first, int last, String why) {
        return IntStream.rangeClosed(first, last).mapToObj(number -> "- `step:" + slice + ":" + number + "`: " + why + "\n").collect(Collectors.joining());
    }

    private static List<ConsoleSitrep.Step> stopsOf(List<ConsoleSitrep.Ticket> tickets) {
        assertThat(tickets).hasSize(1);
        return tickets.getFirst().steps();
    }

    private ConsoleSitrep consoleSitrep() {
        return PresenterFixtures.sitrepConsolePresenter(home.home()).present(home.fleetSnapshot().snapshot(), TestHome.START, ManualClock.UTC, "laptop",
                CaptainAddress.DEFAULT, Presence.presentSince(TestHome.START), SpeechState.off(TestHome.START), _ -> Map.of(), _ -> Map.of());
    }
}
