package io.github.ythibos.edi.domain.ticket;

import static io.github.ythibos.edi.domain.ticket.TicketFixtures.atMinute;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.task;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.test;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.todo;
import static io.github.ythibos.edi.domain.ticket.TicketFixtures.working;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.CheckVerdict;
import io.github.ythibos.edi.domain.delivery.RecordedStepEvent;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingPutBack;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;

class SliceCompletionTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");

    @Test
    void completesASliceAtTheLaterOfItsMergeAndTheTickOfItsLastStepNotAtItsLanding() {
        SliceCompletion withoutSteps = lampWith();
        SliceCompletion withTwoSteps = lampWith(listed(5), ticked(8, 1), ticked(20, 2));

        assertThat(withoutSteps.stoodBefore(atMinute(5))).isFalse();
        assertThat(withoutSteps.stoodBefore(atMinute(6))).isTrue();
        assertThat(withTwoSteps.stoodBefore(atMinute(20))).isFalse();
        assertThat(withTwoSteps.stoodBefore(atMinute(21))).isTrue();
    }

    @Test
    void completesASliceAtTheCheckThatTickedItsLastStep() {
        SliceCompletion lamp = lampWith(listed(5), ticked(8, 1), checked(30, 2));

        assertThat(lamp.stoodBefore(atMinute(30))).isFalse();
        assertThat(lamp.stoodBefore(atMinute(31))).isTrue();
    }

    @Test
    void keepsASliceIncompleteWhileACheckOfThePrimaryIsOpen() {
        WrittenStep check = new WrittenStep(StepKind.CHECK, "`lamp status` -> it burns", List.of());
        RecordedStepEvent listed = new RecordedStepEvent(atMinute(5), new StepsAfterLandingListed(LAMP, List.of(check), List.of(), List.of()));

        assertThat(lampWith(listed).stoodBefore(atMinute(90))).isFalse();
        assertThat(lampWith(listed, checked(30, 1)).stoodBefore(atMinute(31))).isTrue();
    }

    @Test
    void remembersThatASliceWasCompleteBeforeTheCaptainPutAStepBackAndCompletesItAgainWithHisTick() {
        SliceCompletion lamp = lampWith(listed(5), ticked(8, 1), checked(10, 2), putBack(40, 2), ticked(60, 2));

        assertThat(lamp.stoodBefore(atMinute(30))).isTrue();
        assertThat(lamp.stoodBefore(atMinute(50))).isFalse();
        assertThat(lamp.stoodBefore(atMinute(70))).isTrue();
    }

    @Test
    void neverCompletesASliceThatIsNotMerged() {
        SliceCompletion bell = new SliceCompletion(working("hang-bell", "HRB-36", "harbour", 2), List.of(), List.of());

        assertThat(bell.stoodBefore(atMinute(90))).isFalse();
    }

    @Test
    void completesADroppedSliceWhenItWasDropped() {
        SliceCompletion buoy = new SliceCompletion(task("paint-buoy", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.DROPPED, 3), List.of(), List.of());

        assertThat(buoy.stoodBefore(atMinute(3))).isFalse();
        assertThat(buoy.stoodBefore(atMinute(4))).isTrue();
    }

    private static SliceCompletion lampWith(RecordedStepEvent... stepEvents) {
        Task lamp = task("fit-lamp", TaskKind.SHIP, "HRB-36", "harbour", TaskStage.LANDED, 1);
        List<StageReached> stages = List.of(new StageReached(atMinute(4), TaskStage.READY, "its request is ready"),
                new StageReached(atMinute(5), TaskStage.MERGED, "its request merged"), new StageReached(atMinute(40), TaskStage.LANDED, "it landed"));
        return new SliceCompletion(lamp, stages, List.of(stepEvents));
    }

    private static RecordedStepEvent listed(int minute) {
        return new RecordedStepEvent(atMinute(minute),
                new StepsAfterLandingListed(LAMP, List.of(test("Look at the lamp."), todo("Tell the crew.")), List.of(), List.of()));
    }

    private static RecordedStepEvent ticked(int minute, int step) {
        return new RecordedStepEvent(atMinute(minute), new StepAfterLandingClosed(LAMP, step, "I did it"));
    }

    private static RecordedStepEvent checked(int minute, int step) {
        return new RecordedStepEvent(atMinute(minute), new StepAfterLandingChecked(LAMP, step, passedAt(minute)));
    }

    private static RecordedStepEvent putBack(int minute, int step) {
        return new RecordedStepEvent(atMinute(minute), new StepAfterLandingPutBack(LAMP, step, passedAt(minute)));
    }

    private static StepCheck passedAt(int minute) {
        return new StepCheck("lamp status", "it burns", CheckVerdict.PASSED, atMinute(minute));
    }
}
