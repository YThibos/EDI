package io.github.ythibos.edi.domain.ticket;

import static io.github.ythibos.edi.domain.ticket.TicketFixtures.NOTHING_COMPLETE;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.NO_EVERGREEN;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.atMinute;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.completedAtMinutes;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.keyedAndCompletedAtMinutes;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.landing;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.look;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.merged;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.task;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.test;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.todo;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.working;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedOnACheck;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;

class BoxesOfStepsTest {

    private static final String[] SEVEN_SLICES = {"o1-quay", "o3a-quay", "o3b-quay", "j1-pier", "j2-pier", "j3-pier", "j6-pier"};
    private static final int[] STEPS_OF_EACH = {5, 3, 3, 2, 3, 4, 2};

    @Test
    void gathersSevenMergedSlicesInTwoProjectsIntoOneTicketBoxWithTheTestsOfTheFeatureBeforeItsToDos() {
        List<Task> slices = sevenMergedSlicesAndOneQueued();
        List<StepsOfALanding> landings = landingsOfTheSevenSlices();

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(slices, List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(boxes.deliveries()).isEmpty();
        assertThat(boxes.quietTickets()).isEmpty();
        assertThat(boxes.tickets()).singleElement().satisfies(ticket -> {
            assertThat(ticket.call()).hasToString("ticket:HRB-36");
            assertThat(ticket.ticket().slices()).extracting(slice -> slice.intake().projects().getFirst().value()).containsOnly("quay", "pier");
            assertThat(ticket.inOrderOfKind()).hasSize(22);
            assertThat(ticket.inOrderOfKind()).extracting(step -> step.written().kind()).isSortedAccordingTo(Enum::compareTo);
            assertThat(ticket.inOrderOfKind().getFirst().call()).hasToString("step:o1-quay:1");
            assertThat(ticket.inOrderOfKind().getLast().call()).hasToString("step:j6-pier:2");
            assertThat(ticket.ticket().stillToBeMerged()).extracting(slice -> slice.id().value()).containsExactly("j7-pier");
        });
    }

    @Test
    void showsAStepWithNoKindAfterTheToDosInTheOrderOfItsSlice() {
        List<Task> slices = List.of(merged("fit-lamp", "HRB-40", "harbour", 1), merged("hang-bell", "HRB-40", "harbour", 2));
        List<StepsOfALanding> landings = List.of(
                landing("fit-lamp", Set.of(), WrittenStep.unmarked("Look at the lamp at night."), todo("Tell the crew the lamp is lit.")),
                landing("hang-bell", Set.of(), test("Ring the bell from the quay."), WrittenStep.unmarked("Polish the bell.")));

        StepsOfATicket ticket = BoxesOfSteps.of(landings, Tickets.gather(slices, List.of(), NOTHING_COMPLETE, NO_EVERGREEN)).tickets().getFirst();

        assertThat(ticket.inOrderOfKind()).extracting(step -> step.call().toString())
                .containsExactly("step:hang-bell:1", "step:fit-lamp:2", "step:fit-lamp:1", "step:hang-bell:2");
    }

    @Test
    void keepsATicketWithOneDeliveryAsADeliveryBox() {
        List<StepsOfALanding> landings = List.of(landing("fit-lamp", Set.of(), test("Look at the lamp from the quay.")));

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(List.of(merged("fit-lamp", "HRB-41", "harbour", 1)), List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(boxes.deliveries()).extracting(StepsOfALanding::task).extracting(Object::toString).containsExactly("fit-lamp");
        assertThat(boxes.tickets()).isEmpty();
        assertThat(boxes.quietTickets()).isEmpty();
    }

    @Test
    void keepsATicketWithNothingOpenAndASliceStillToMergeAsAQuietLineUntilTheNextMergeBringsSteps() {
        List<Task> atWork = List.of(merged("fit-lamp", "HRB-42", "harbour", 1), working("hang-bell", "HRB-42", "harbour", 2));
        List<StepsOfALanding> ticked = List.of(landing("fit-lamp", Set.of(1, 2), test("Look at the lamp from the quay."), todo("Tell the crew.")));

        BoxesOfSteps quiet = BoxesOfSteps.of(ticked, Tickets.gather(atWork, List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(quiet.tickets()).isEmpty();
        assertThat(quiet.quietTickets()).singleElement().satisfies(ticket -> assertThat(ticket.ticket().stillToBeMerged())
                .extracting(slice -> slice.id().value()).containsExactly("hang-bell"));

        List<Task> bothMerged = List.of(merged("fit-lamp", "HRB-42", "harbour", 1), merged("hang-bell", "HRB-42", "harbour", 2));
        List<StepsOfALanding> withTheNextMerge = new ArrayList<>(ticked);
        withTheNextMerge.add(landing("hang-bell", Set.of(), test("Ring the bell from the quay.")));

        BoxesOfSteps again = BoxesOfSteps.of(withTheNextMerge, Tickets.gather(bothMerged, List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(again.quietTickets()).isEmpty();
        assertThat(again.tickets()).singleElement().satisfies(ticket -> assertThat(ticket.open()).extracting(StepAfterLanding::call)
                .extracting(Object::toString).containsExactly("step:hang-bell:1"));
    }

    @Test
    void keepsTheStopsOfATicketQuietWhileASliceIsAtWorkAndLeavesItsToDosOnTheList() {
        List<Task> slices = List.of(merged("fit-lamp", "HRB-47", "harbour", 1), working("hang-bell", "HRB-47", "harbour", 2));
        List<StepsOfALanding> landings = List.of(landing("fit-lamp", Set.of(2), look("See the lamp from the quay."), look("See the lamp by day."),
                todo("Restart the gateway on the test server.")));

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(slices, List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(boxes.tickets()).singleElement().satisfies(ticket -> assertThat(callsOf(ticket)).containsExactly("step:fit-lamp:3"));
        assertThat(boxes.quietTickets()).singleElement().satisfies(quiet -> assertThat(callsOf(quiet)).containsExactly("step:fit-lamp:1", "step:fit-lamp:2"));
    }

    @Test
    void bringsTheStopsOntoTheListAsOneEntryOnceNoSliceIsAtWorkAlsoWithASliceThatHasNotStarted() {
        List<Task> slices = List.of(merged("fit-lamp", "HRB-47", "harbour", 1), merged("hang-bell", "HRB-47", "harbour", 2),
                task("ring-bell", TaskKind.SHIP, "HRB-47", "harbour", TaskStage.QUEUED, 3));
        List<StepsOfALanding> landings = List.of(landing("fit-lamp", Set.of(), look("See the lamp from the quay.")),
                landing("hang-bell", Set.of(), look("See the bell from the quay.")));

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(slices, List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(boxes.tickets()).singleElement().satisfies(ticket -> assertThat(callsOf(ticket)).containsExactly("step:fit-lamp:1", "step:hang-bell:1"));
        assertThat(boxes.quietTickets()).isEmpty();
    }

    @Test
    void holdsNoAskForTheCaptainsWordInAnyBoxAndNoQuietLineBesideOne() {
        WrittenStep ask = new WrittenStep(StepKind.WORD, "server", "Restart the gateway on the test server.", List.of());
        List<Task> slices = List.of(merged("fit-lamp", "HRB-48", "harbour", 1), working("hang-bell", "HRB-48", "harbour", 2));
        List<StepsOfALanding> landings = List.of(landing("fit-lamp", Set.of(1), look("See the lamp from the quay."), ask), landing("ring-bell", Set.of(), ask));

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(slices, List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(boxes).isEqualTo(new BoxesOfSteps(List.of(), List.of(), List.of()));
    }

    @Test
    void leavesTheListOnceTheLastSliceCompletesTheTicket() {
        List<Task> bothMerged = List.of(merged("fit-lamp", "HRB-43", "harbour", 1), merged("hang-bell", "HRB-43", "harbour", 2));
        List<StepsOfALanding> allTicked = List.of(landing("fit-lamp", Set.of(1), test("Look at the lamp from the quay.")),
                landing("hang-bell", Set.of(1), todo("Tell the crew the bell is hung.")));

        BoxesOfSteps boxes = BoxesOfSteps.of(allTicked, Tickets.gather(bothMerged, List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(boxes.deliveries()).isEmpty();
        assertThat(boxes.tickets()).isEmpty();
        assertThat(boxes.quietTickets()).isEmpty();
    }

    @Test
    void showsTheMergeOfANewRoundAsADeliveryBoxOnceEveryEarlierShipOnItsKeyIsMergedAndTicked() {
        List<Task> ships = List.of(merged("fit-lamp", "HRB-44", "harbour", 1), merged("hang-bell", "HRB-44", "harbour", 2),
                merged("paint-buoy", "HRB-44", "harbour", 30));
        List<StepsOfALanding> landings = List.of(landing("fit-lamp", Set.of(1), test("Look at the lamp from the quay.")),
                landing("hang-bell", Set.of(1), todo("Tell the crew the bell is hung.")), landing("paint-buoy", Set.of(), test("Row round the buoy.")));

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(ships, List.of(), completedAtMinutes(Map.of("fit-lamp", 10, "hang-bell", 12)), NO_EVERGREEN));

        assertThat(boxes.deliveries()).extracting(StepsOfALanding::task).extracting(Object::toString).containsExactly("paint-buoy");
        assertThat(boxes.tickets()).isEmpty();
        assertThat(boxes.quietTickets()).isEmpty();
    }

    @Test
    void showsNoQuietLineForAnOlderTaskKeyedOntoAFinishedKeyAndADeliveryBoxOnceItMergesWithSteps() {
        List<StepsOfALanding> ticked = List.of(landing("fit-lamp", Set.of(1), test("Look at the lamp from the quay.")),
                landing("hang-bell", Set.of(1), todo("Tell the crew the bell is hung.")));
        SliceMoments moments = keyedAndCompletedAtMinutes(Map.of("chart-quay", 30), Map.of("fit-lamp", 10, "hang-bell", 12));
        List<Task> atWork = List.of(working("chart-quay", "HRB-46", "harbour", 0), merged("fit-lamp", "HRB-46", "harbour", 1),
                merged("hang-bell", "HRB-46", "harbour", 2));
        List<Task> allMerged = List.of(merged("chart-quay", "HRB-46", "harbour", 0), merged("fit-lamp", "HRB-46", "harbour", 1),
                merged("hang-bell", "HRB-46", "harbour", 2));
        List<StepsOfALanding> withItsMerge = new ArrayList<>(ticked);
        withItsMerge.add(landing("chart-quay", Set.of(), test("Read the new chart of the quay.")));

        BoxesOfSteps quiet = BoxesOfSteps.of(ticked, Tickets.gather(atWork, List.of(), moments, NO_EVERGREEN));
        BoxesOfSteps afterItsMerge = BoxesOfSteps.of(withItsMerge, Tickets.gather(allMerged, List.of(), moments, NO_EVERGREEN));

        assertThat(quiet.quietTickets()).isEmpty();
        assertThat(quiet.tickets()).isEmpty();
        assertThat(afterItsMerge.deliveries()).extracting(StepsOfALanding::task).extracting(Object::toString).containsExactly("chart-quay");
        assertThat(afterItsMerge.tickets()).isEmpty();
    }

    @Test
    void keepsASliceThatCompletesWhileItsRoundIsOpenInTheTicketBoxWithItsStepsStruckThrough() {
        List<Task> ships = List.of(merged("fit-lamp", "HRB-45", "harbour", 1), merged("hang-bell", "HRB-45", "harbour", 2));
        List<StepsOfALanding> landings = List.of(landing("fit-lamp", Set.of(1), test("Look at the lamp from the quay.")),
                landing("hang-bell", Set.of(), todo("Tell the crew the bell is hung.")));

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(ships, List.of(), completedAtMinutes(Map.of("fit-lamp", 10)), NO_EVERGREEN));

        assertThat(boxes.deliveries()).isEmpty();
        assertThat(boxes.tickets()).singleElement().satisfies(ticket -> {
            assertThat(ticket.inOrderOfKind()).extracting(step -> step.call().toString()).containsExactly("step:fit-lamp:1", "step:hang-bell:1");
            assertThat(ticket.inOrderOfKind()).extracting(step -> ticket.landingOf(step).standingOf(step).isOpen()).containsExactly(false, true);
        });
    }

    @Test
    void showsNoBoxAndNoQuietLineForATicketWhoseStepsWereAllCheckedForTheCaptain() {
        List<Task> slices = List.of(merged("fit-lamp", "HRB-40", "harbour", 1), working("hang-bell", "HRB-40", "harbour", 2));
        StepCheck passed = StepCheck.reported("lamp --test", "it burns", "passed", atMinute(3));
        StepsOfALanding listed = landing("fit-lamp", Set.of(), todo("Read the lamp's health."));
        StepsOfALanding checked = new StepsOfALanding(listed.task(), listed.steps(), Map.of(1, new TickedOnACheck(passed)), List.of(), List.of());

        BoxesOfSteps boxes = BoxesOfSteps.of(List.of(checked), Tickets.gather(slices, List.of(), NOTHING_COMPLETE, NO_EVERGREEN));

        assertThat(boxes).isEqualTo(new BoxesOfSteps(List.of(), List.of(), List.of()));
    }

    @Test
    void keepsEveryShipOnAnEvergreenKeyAsADeliveryBoxAndNeverShowsAQuietLineForIt() {
        List<Task> ships = List.of(merged("bump-deps", "HRB-1", "harbour", 1), task("bump-plugins", TaskKind.SHIP, "HRB-1", "harbour", TaskStage.QUEUED, 2));
        Set<WorkKey> evergreen = Set.of(WorkKey.parse("HRB-1"));

        BoxesOfSteps open = BoxesOfSteps.of(List.of(landing("bump-deps", Set.of(), test("Start the gateway on the new libraries."))),
                Tickets.gather(ships, List.of(), NOTHING_COMPLETE, evergreen));
        BoxesOfSteps ticked = BoxesOfSteps.of(List.of(landing("bump-deps", Set.of(1), test("Start the gateway on the new libraries."))),
                Tickets.gather(ships, List.of(), NOTHING_COMPLETE, evergreen));

        assertThat(open.deliveries()).extracting(StepsOfALanding::task).extracting(Object::toString).containsExactly("bump-deps");
        assertThat(open.tickets()).isEmpty();
        assertThat(ticked.deliveries()).isEmpty();
        assertThat(ticked.quietTickets()).isEmpty();
    }

    private static List<String> callsOf(StepsOfATicket ticket) {
        return ticket.inOrderOfKind().stream().map(step -> step.call().toString()).toList();
    }

    private static List<Task> sevenMergedSlicesAndOneQueued() {
        List<Task> slices = new ArrayList<>(IntStream.range(0, SEVEN_SLICES.length)
                .mapToObj(index -> merged(SEVEN_SLICES[index], "HRB-36", SEVEN_SLICES[index].endsWith("quay") ? "quay" : "pier", index)).toList());
        slices.add(task("j7-pier", TaskKind.SHIP, "HRB-36", "pier", TaskStage.QUEUED, SEVEN_SLICES.length));
        return slices;
    }

    private static List<StepsOfALanding> landingsOfTheSevenSlices() {
        return IntStream.range(0, SEVEN_SLICES.length).mapToObj(index -> landing(SEVEN_SLICES[index], Set.of(), stepsOf(SEVEN_SLICES[index], STEPS_OF_EACH[index])))
                .toList();
    }

    private static WrittenStep[] stepsOf(String slice, int count) {
        return IntStream.range(0, count)
                .mapToObj(index -> new WrittenStep(index % 2 == 0 ? StepKind.TEST : StepKind.DO, "Check part " + (index + 1) + " of " + slice + ".", List.of()))
                .toArray(WrittenStep[]::new);
    }
}
