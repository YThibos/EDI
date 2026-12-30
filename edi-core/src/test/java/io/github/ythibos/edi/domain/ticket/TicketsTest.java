package io.github.ythibos.edi.domain.ticket;

import static io.github.ythibos.edi.domain.ticket.TicketFixtures.NOTHING_COMPLETE;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.NO_EVERGREEN;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.completedAtMinutes;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.keyedAndCompletedAtMinutes;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.merged;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.task;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.working;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.Slice;
import io.github.ythibos.edi.domain.plan.SliceWait;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;

class TicketsTest {

    @Test
    void gathersTheShipsOnOneWorkKeyAcrossProjectsInTheOrderTheyWereFiled() {
        List<Task> tasks = List.of(merged("light-pier", "HRB-36", "harbour", 2), merged("fit-lamp", "HRB-36", "lighthouse", 1),
                working("paint-buoy", "HRB-37", "harbour", 3), task("chart-reef", TaskKind.SCOUT, "HRB-36", "harbour", TaskStage.DELIVERED, 0));

        List<Ticket> tickets = Tickets.gather(tasks, List.of(), NOTHING_COMPLETE, NO_EVERGREEN);

        assertThat(tickets).extracting(ticket -> ticket.key().toString(), ticket -> ticket.slices().stream().map(slice -> slice.id().value()).toList())
                .containsExactly(tuple("HRB-36", List.of("fit-lamp", "light-pier")), tuple("HRB-37", List.of("paint-buoy")));
        assertThat(tickets.getFirst().gathersSeveralSlices()).isTrue();
        assertThat(tickets.getLast().gathersSeveralSlices()).isFalse();
    }

    @Test
    void gathersTheSlicesOfAPlanOnSeveralKeysUnderThePlansKeyWithEveryTaskOnASlicesKey() {
        List<Task> tasks = List.of(merged("fit-lamp", "HRB-51", "harbour", 1), working("paint-buoy", "HRB-52", "harbour", 2),
                merged("fit-lamp-again", "HRB-51", "harbour", 3), merged("oil-gate", "HRB-60", "harbour", 4));

        List<Ticket> tickets = Tickets.gather(tasks, List.of(plan("HRB-50", "fit-lamp", "paint-buoy")), NOTHING_COMPLETE, NO_EVERGREEN);

        assertThat(tickets).extracting(ticket -> ticket.key().toString(), ticket -> ticket.slices().stream().map(slice -> slice.id().value()).toList())
                .containsExactly(tuple("HRB-50", List.of("fit-lamp", "paint-buoy", "fit-lamp-again")), tuple("HRB-60", List.of("oil-gate")));
        assertThat(tickets.getFirst().call()).hasToString("ticket:HRB-50");
    }

    @Test
    void namesTheSlicesStillToMergeAndLeavesADroppedSliceOutOfTheTicket() {
        Ticket ticket = Tickets.gather(List.of(merged("fit-lamp", "HRB-36", "harbour", 1), working("light-pier", "HRB-36", "harbour", 2),
                task("tune-horn", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.QUEUED, 3)), List.of(), NOTHING_COMPLETE, NO_EVERGREEN).getFirst();
        Ticket withADroppedSlice = Tickets.gather(List.of(merged("fit-lamp", "HRB-36", "harbour", 1),
                task("light-pier", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.DROPPED, 2)), List.of(), NOTHING_COMPLETE, NO_EVERGREEN).getFirst();

        assertThat(ticket.stillToBeMerged()).extracting(slice -> slice.id().value()).containsExactly("light-pier", "tune-horn");
        assertThat(Ticket.nameOf(ticket.slices().getFirst())).isEqualTo("fit-lamp");
        assertThat(withADroppedSlice.slices()).extracting(slice -> slice.id().value()).containsExactly("fit-lamp");
        assertThat(withADroppedSlice.gathersSeveralSlices()).isFalse();
    }

    @Test
    void leavesATaskWithoutAKeyOutsideAnyTicket() {
        assertThat(Tickets.gather(List.of(task("sweep-quay", TaskKind.SHIP, null, "harbour", TaskStage.MERGED, 1)), List.of(), NOTHING_COMPLETE, NO_EVERGREEN)).isEmpty();
    }

    @Test
    void startsAFreshRoundWithTheShipsFiledAfterEveryShipFiledEarlierOnTheKeyWasComplete() {
        List<Task> tasks = List.of(merged("fit-lamp", "HRB-36", "harbour", 1), merged("hang-bell", "HRB-36", "harbour", 2),
                working("paint-buoy", "HRB-36", "harbour", 30), task("tune-horn", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.QUEUED, 31));

        List<Ticket> tickets = Tickets.gather(tasks, List.of(), completedAtMinutes(Map.of("fit-lamp", 10, "hang-bell", 12)), NO_EVERGREEN);

        assertThat(tickets).singleElement().satisfies(ticket -> {
            assertThat(ticket.slices()).extracting(slice -> slice.id().value()).containsExactly("paint-buoy", "tune-horn");
            assertThat(ticket.shipsOfEveryRound()).extracting(ship -> ship.id().value())
                    .containsExactly("fit-lamp", "hang-bell", "paint-buoy", "tune-horn");
        });
    }

    @Test
    void keepsAShipFiledWhileAnEarlierShipWasStillOpenInTheRoundOfThatShip() {
        List<Task> tasks = List.of(merged("fit-lamp", "HRB-36", "harbour", 1), merged("hang-bell", "HRB-36", "harbour", 5),
                working("paint-buoy", "HRB-36", "harbour", 11));

        List<Ticket> tickets = Tickets.gather(tasks, List.of(), completedAtMinutes(Map.of("fit-lamp", 10, "hang-bell", 12)), NO_EVERGREEN);

        assertThat(tickets).singleElement().extracting(ticket -> ticket.slices().stream().map(slice -> slice.id().value()).toList())
                .isEqualTo(List.of("fit-lamp", "hang-bell", "paint-buoy"));
    }

    @Test
    void holdsANewRoundOpenWhileAShipDroppedLaterWasStillOpenWhenTheNextShipWasFiled() {
        List<Task> tasks = List.of(merged("fit-lamp", "HRB-36", "harbour", 1), task("light-pier", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.DROPPED, 2),
                working("paint-buoy", "HRB-36", "harbour", 11));

        List<Ticket> tickets = Tickets.gather(tasks, List.of(), completedAtMinutes(Map.of("fit-lamp", 10, "light-pier", 20)), NO_EVERGREEN);

        assertThat(tickets).singleElement().extracting(ticket -> ticket.slices().stream().map(slice -> slice.id().value()).toList())
                .isEqualTo(List.of("fit-lamp", "paint-buoy"));
    }

    @Test
    void ordersTheShipsOfAKeyByTheMomentEachJoinedItSoAnOlderTaskKeyedOntoAFinishedKeyStartsTheNextRoundAlone() {
        List<Task> tasks = List.of(working("chart-quay", "HRB-36", "harbour", 0), merged("fit-lamp", "HRB-36", "harbour", 1),
                merged("hang-bell", "HRB-36", "harbour", 2));

        List<Ticket> tickets = Tickets.gather(tasks, List.of(), keyedAndCompletedAtMinutes(Map.of("chart-quay", 30), Map.of("fit-lamp", 10, "hang-bell", 12)),
                NO_EVERGREEN);

        assertThat(tickets).singleElement().extracting(ticket -> ticket.slices().stream().map(slice -> slice.id().value()).toList())
                .isEqualTo(List.of("chart-quay"));
    }

    @Test
    void formsNoTicketOnAnEvergreenKey() {
        List<Task> tasks = List.of(merged("bump-deps", "HRB-1", "harbour", 1), working("bump-plugins", "HRB-1", "harbour", 2),
                merged("fit-lamp", "HRB-36", "harbour", 3), working("hang-bell", "HRB-36", "harbour", 4));

        List<Ticket> tickets = Tickets.gather(tasks, List.of(), NOTHING_COMPLETE, Set.of(WorkKey.parse("HRB-1")));

        assertThat(tickets).extracting(ticket -> ticket.key().toString()).containsExactly("HRB-36");
    }

    private static Plan plan(String key, String... slices) {
        List<Slice> numbered = IntStream.range(0, slices.length)
                .mapToObj(index -> new Slice(index + 1, new TaskId(slices[index]), CategoryId.IMPLEMENTATION, new SliceWait.None())).toList();
        return new Plan(new PlanHeading(WorkKey.parse(key), "Light the harbour", new ProjectName("harbour"), "docs/plan.md", PlanGo.named("D44"), 2, null),
                numbered);
    }
}
