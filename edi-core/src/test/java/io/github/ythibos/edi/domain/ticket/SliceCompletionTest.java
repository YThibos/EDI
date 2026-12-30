package io.github.ythibos.edi.domain.ticket;

import static io.github.ythibos.edi.domain.ticket.TicketFixtures.atMinute;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.landing;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.merged;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.task;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.test;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.todo;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.working;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.RecordedEvent;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;

class SliceCompletionTest {

    @Test
    void countsASliceCompleteOnceItIsMergedWithEveryStepOfItsListingTickedOrOnceItIsDropped() {
        Task lamp = merged("fit-lamp", "HRB-36", "harbour", 1);

        assertThat(SliceCompletion.isComplete(lamp, Optional.of(landing("fit-lamp", Set.of(1), test("Look at the lamp."), todo("Tell the crew."))))).isFalse();
        assertThat(SliceCompletion.isComplete(lamp, Optional.of(landing("fit-lamp", Set.of(1, 2), test("Look at the lamp."), todo("Tell the crew."))))).isTrue();
        assertThat(SliceCompletion.isComplete(lamp, Optional.empty())).isTrue();
        assertThat(SliceCompletion.isComplete(working("hang-bell", "HRB-36", "harbour", 2), Optional.empty())).isFalse();
        assertThat(SliceCompletion.isComplete(task("paint-buoy", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.DROPPED, 3), Optional.empty())).isTrue();
    }

    @Test
    void completesASliceAtTheLaterOfItsMergeAndTheTickOfItsLastStepNotAtItsLanding() {
        Task lamp = task("fit-lamp", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.LANDED, 1);
        List<StageReached> stages = List.of(new StageReached(atMinute(4), TaskStage.READY, "its request is ready"),
                new StageReached(atMinute(5), TaskStage.MERGED, "its request merged"), new StageReached(atMinute(40), TaskStage.LANDED, "it landed"));

        assertThat(SliceCompletion.momentOf(lamp, stages, List.of(ticked(8), ticked(20)))).isEqualTo(atMinute(20));
        assertThat(SliceCompletion.momentOf(lamp, stages, List.of(ticked(8), checked(30)))).isEqualTo(atMinute(30));
        assertThat(SliceCompletion.momentOf(lamp, stages, List.of())).isEqualTo(atMinute(5));
    }

    @Test
    void completesADroppedSliceWhenItWasDropped() {
        Task dropped = task("paint-buoy", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.DROPPED, 3);

        assertThat(SliceCompletion.momentOf(dropped, List.of(), List.of())).isEqualTo(dropped.closed());
    }

    private static RecordedEvent checked(int minute) {
        return new RecordedEvent(minute, atMinute(minute), Actor.PRIMARY, "StepAfterLandingChecked", new TaskId("fit-lamp"));
    }

    private static RecordedEvent ticked(int minute) {
        return new RecordedEvent(minute, atMinute(minute), Actor.CAPTAIN, "StepAfterLandingClosed", new TaskId("fit-lamp"));
    }
}
