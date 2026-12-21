package io.github.ythibos.edi.domain.ticket;

import static io.github.ythibos.edi.domain.ticket.TicketFixtures.landing;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.merged;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.test;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.todo;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.working;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.task.Task;

class BoxesOfStepsTest {

    private static final String[] SEVEN_SLICES = {"o1-quay", "o3a-quay", "o3b-quay", "j1-pier", "j2-pier", "j3-pier", "j6-pier"};
    private static final int[] STEPS_OF_EACH = {5, 3, 3, 2, 3, 4, 2};

    @Test
    void gathersSevenMergedSlicesInTwoProjectsIntoOneTicketBoxWithTheTestsOfTheFeatureBeforeItsToDos() {
        List<Task> slices = sevenMergedSlicesAndOneAtWork();
        List<StepsOfALanding> landings = landingsOfTheSevenSlices();

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(slices, List.of()));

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

        StepsOfATicket ticket = BoxesOfSteps.of(landings, Tickets.gather(slices, List.of())).tickets().getFirst();

        assertThat(ticket.inOrderOfKind()).extracting(step -> step.call().toString())
                .containsExactly("step:hang-bell:1", "step:fit-lamp:2", "step:fit-lamp:1", "step:hang-bell:2");
    }

    @Test
    void keepsATicketWithOneDeliveryAsADeliveryBox() {
        List<StepsOfALanding> landings = List.of(landing("fit-lamp", Set.of(), test("Look at the lamp from the quay.")));

        BoxesOfSteps boxes = BoxesOfSteps.of(landings, Tickets.gather(List.of(merged("fit-lamp", "HRB-41", "harbour", 1)), List.of()));

        assertThat(boxes.deliveries()).extracting(StepsOfALanding::task).extracting(Object::toString).containsExactly("fit-lamp");
        assertThat(boxes.tickets()).isEmpty();
        assertThat(boxes.quietTickets()).isEmpty();
    }

    @Test
    void keepsATicketWithNothingOpenAndASliceStillToMergeAsAQuietLineUntilTheNextMergeBringsSteps() {
        List<Task> atWork = List.of(merged("fit-lamp", "HRB-42", "harbour", 1), working("hang-bell", "HRB-42", "harbour", 2));
        List<StepsOfALanding> ticked = List.of(landing("fit-lamp", Set.of(1, 2), test("Look at the lamp from the quay."), todo("Tell the crew.")));

        BoxesOfSteps quiet = BoxesOfSteps.of(ticked, Tickets.gather(atWork, List.of()));

        assertThat(quiet.tickets()).isEmpty();
        assertThat(quiet.quietTickets()).singleElement().satisfies(ticket -> assertThat(ticket.ticket().stillToBeMerged())
                .extracting(slice -> slice.id().value()).containsExactly("hang-bell"));

        List<Task> bothMerged = List.of(merged("fit-lamp", "HRB-42", "harbour", 1), merged("hang-bell", "HRB-42", "harbour", 2));
        List<StepsOfALanding> withTheNextMerge = new ArrayList<>(ticked);
        withTheNextMerge.add(landing("hang-bell", Set.of(), test("Ring the bell from the quay.")));

        BoxesOfSteps again = BoxesOfSteps.of(withTheNextMerge, Tickets.gather(bothMerged, List.of()));

        assertThat(again.quietTickets()).isEmpty();
        assertThat(again.tickets()).singleElement().satisfies(ticket -> assertThat(ticket.open()).extracting(StepAfterLanding::call)
                .extracting(Object::toString).containsExactly("step:hang-bell:1"));
    }

    @Test
    void leavesTheListOnceTheLastSliceCompletesTheTicket() {
        List<Task> bothMerged = List.of(merged("fit-lamp", "HRB-43", "harbour", 1), merged("hang-bell", "HRB-43", "harbour", 2));
        List<StepsOfALanding> allTicked = List.of(landing("fit-lamp", Set.of(1), test("Look at the lamp from the quay.")),
                landing("hang-bell", Set.of(1), todo("Tell the crew the bell is hung.")));

        BoxesOfSteps boxes = BoxesOfSteps.of(allTicked, Tickets.gather(bothMerged, List.of()));

        assertThat(boxes.deliveries()).isEmpty();
        assertThat(boxes.tickets()).isEmpty();
        assertThat(boxes.quietTickets()).isEmpty();
    }

    private static List<Task> sevenMergedSlicesAndOneAtWork() {
        List<Task> slices = new ArrayList<>(IntStream.range(0, SEVEN_SLICES.length)
                .mapToObj(index -> merged(SEVEN_SLICES[index], "HRB-36", SEVEN_SLICES[index].endsWith("quay") ? "quay" : "pier", index)).toList());
        slices.add(working("j7-pier", "HRB-36", "pier", SEVEN_SLICES.length));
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
