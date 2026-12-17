package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.task.TaskId;

class StepsOfALandingTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId BUOY = new TaskId("paint-buoy");

    @Test
    void keepsEveryStepOfTheLatestListingOfEachDeliveryWithTheOnesTheCaptainClosed() {
        List<DomainEvent> events = List.of(
                listed(LAMP, "Run the simulator script.", "Restart the gateway.", "Tell the crew."),
                listed(BUOY, "Check the paint."),
                new StepAfterLandingClosed(LAMP, 2, "I restarted it"));

        List<StepsOfALanding> landings = StepsOfALanding.amongEvents(events);

        assertThat(landings).extracting(StepsOfALanding::call).containsExactly(new CallKey.OfTheSteps(LAMP), new CallKey.OfTheSteps(BUOY));
        StepsOfALanding lamp = landings.getFirst();
        assertThat(lamp.steps()).extracting(StepAfterLanding::number, lamp::isClosed).containsExactly(tuple(1, false), tuple(2, true), tuple(3, false));
        assertThat(lamp.open()).extracting(StepAfterLanding::number).containsExactly(1, 3);
        assertThat(lamp.waitsOnTheCaptain()).isTrue();
    }

    @Test
    void waitsOnTheCaptainNoLongerOnceEveryStepIsClosed() {
        List<DomainEvent> events = List.of(
                listed(LAMP, "Run the simulator script.", "Restart the gateway."),
                new StepAfterLandingClosed(LAMP, 1, "Done"),
                new StepAfterLandingClosed(LAMP, 2, "Done"));

        assertThat(StepsOfALanding.amongEvents(events)).singleElement().satisfies(lamp -> {
            assertThat(lamp.open()).isEmpty();
            assertThat(lamp.waitsOnTheCaptain()).isFalse();
        });
        assertThat(StepAfterLanding.openAmong(events)).isEmpty();
    }

    private static StepsAfterLandingListed listed(TaskId task, String... steps) {
        return new StepsAfterLandingListed(task, List.of(steps).stream().map(WrittenStep::unmarked).toList(), List.of());
    }
}
