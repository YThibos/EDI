package io.github.ythibos.edi.domain.ticket;

import static io.github.ythibos.edi.domain.ticket.TicketFixtures.merged;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.task;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.working;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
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

        List<Ticket> tickets = Tickets.gather(tasks, List.of());

        assertThat(tickets).extracting(ticket -> ticket.key().toString(), ticket -> ticket.slices().stream().map(slice -> slice.id().value()).toList())
                .containsExactly(tuple("HRB-36", List.of("fit-lamp", "light-pier")), tuple("HRB-37", List.of("paint-buoy")));
        assertThat(tickets.getFirst().gathersSeveralDeliveries()).isTrue();
        assertThat(tickets.getLast().gathersSeveralDeliveries()).isFalse();
    }

    @Test
    void gathersTheSlicesOfAPlanOnSeveralKeysUnderThePlansKeyWithEveryTaskOnASlicesKey() {
        List<Task> tasks = List.of(merged("fit-lamp", "HRB-51", "harbour", 1), working("paint-buoy", "HRB-52", "harbour", 2),
                merged("fit-lamp-again", "HRB-51", "harbour", 3), merged("oil-gate", "HRB-60", "harbour", 4));

        List<Ticket> tickets = Tickets.gather(tasks, List.of(plan("HRB-50", "fit-lamp", "paint-buoy")));

        assertThat(tickets).extracting(ticket -> ticket.key().toString(), ticket -> ticket.slices().stream().map(slice -> slice.id().value()).toList())
                .containsExactly(tuple("HRB-50", List.of("fit-lamp", "paint-buoy", "fit-lamp-again")), tuple("HRB-60", List.of("oil-gate")));
        assertThat(tickets.getFirst().call()).hasToString("ticket:HRB-50");
    }

    @Test
    void namesTheSlicesStillToMergeAndLeavesADroppedSliceOutOfTheTicket() {
        Ticket ticket = Tickets.gather(List.of(merged("fit-lamp", "HRB-36", "harbour", 1), working("light-pier", "HRB-36", "harbour", 2),
                task("tune-horn", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.QUEUED, 3)), List.of()).getFirst();
        Ticket withADroppedSlice = Tickets.gather(List.of(merged("fit-lamp", "HRB-36", "harbour", 1),
                task("light-pier", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.DROPPED, 2)), List.of()).getFirst();

        assertThat(ticket.stillToBeMerged()).extracting(slice -> slice.id().value()).containsExactly("light-pier", "tune-horn");
        assertThat(Ticket.nameOf(ticket.slices().getFirst())).isEqualTo("fit-lamp");
        assertThat(withADroppedSlice.slices()).extracting(slice -> slice.id().value()).containsExactly("fit-lamp");
        assertThat(withADroppedSlice.gathersSeveralDeliveries()).isFalse();
    }

    @Test
    void leavesATaskWithoutAKeyOutsideAnyTicket() {
        assertThat(Tickets.gather(List.of(task("sweep-quay", TaskKind.SHIP, null, "harbour", TaskStage.MERGED, 1)), List.of())).isEmpty();
    }

    private static Plan plan(String key, String... slices) {
        List<Slice> numbered = IntStream.range(0, slices.length)
                .mapToObj(index -> new Slice(index + 1, new TaskId(slices[index]), CategoryId.IMPLEMENTATION, new SliceWait.None())).toList();
        return new Plan(new PlanHeading(WorkKey.parse(key), "Light the harbour", new ProjectName("harbour"), "docs/plan.md", PlanGo.named("D44"), 2, null),
                numbered);
    }
}
