package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepStanding.FailedItsCheck;
import io.github.ythibos.edi.domain.delivery.StepStanding.NotChecked;
import io.github.ythibos.edi.domain.delivery.StepStanding.PutBack;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingNotChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingPutBack;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.event.DomainEvent.StopReplaced;
import io.github.ythibos.edi.domain.task.TaskId;

class StepsOfALandingTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final TaskId BUOY = new TaskId("paint-buoy");
    private static final Instant AT = Instant.parse("2026-12-29T09:00:00Z");

    @Test
    void keepsEveryStepOfTheLatestListingOfEachDeliveryWithTheOnesTheCaptainClosed() {
        List<DomainEvent> events = List.of(
                listed(LAMP, "Run the simulator script.", "Restart the gateway.", "Tell the crew."),
                listed(BUOY, "Check the paint."),
                new StepAfterLandingClosed(LAMP, 2, "I restarted it"));

        List<StepsOfALanding> landings = StepsOfALanding.amongEvents(events);

        assertThat(landings).extracting(StepsOfALanding::call).containsExactly(new CallKey.OfTheSteps(LAMP), new CallKey.OfTheSteps(BUOY));
        StepsOfALanding lamp = landings.getFirst();
        assertThat(lamp.steps()).extracting(StepAfterLanding::number, step -> lamp.standingOf(step).isOpen()).containsExactly(tuple(1, true), tuple(2, false), tuple(3, true));
        assertThat(lamp.open()).extracting(StepAfterLanding::number).containsExactly(1, 3);
        assertThat(lamp.waitsOnTheCaptain()).isTrue();
    }

    @Test
    void listsAStopAnotherSliceReplacedNeitherAsOpenNorAsDone() {
        StepsOfALanding lamp = StepsOfALanding.amongEvents(List.of(listed(LAMP, "See the lamp.", "See the hook."), new StopReplaced(LAMP, 1, BUOY, null))).getFirst();

        assertThat(lamp.open()).extracting(StepAfterLanding::number).containsExactly(2);
        assertThat(lamp.stepsOfTheCaptain()).extracting(StepAfterLanding::number).containsExactly(2);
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

    @Test
    void takesAStepACheckPassedOffTheCaptainsStepsAndKeepsItsEvidence() {
        StepCheck passed = check("passed");

        StepsOfALanding lamp = lampAfter(new StepAfterLandingChecked(LAMP, 1, passed));

        assertThat(lamp.stepsOfTheCaptain()).extracting(StepAfterLanding::number).containsExactly(2);
        assertThat(lamp.open()).extracting(StepAfterLanding::number).containsExactly(2);
        assertThat(lamp.stepsTickedOnEvidence()).containsExactly(new CheckedStep(lamp.steps().getFirst(), passed));
    }

    @Test
    void keepsAStepWhoseCheckFailedOrCouldNotBeMadeWithTheCaptain() {
        StepCheck failed = check("failed");

        StepsOfALanding lamp = lampAfter(new StepAfterLandingChecked(LAMP, 1, failed), new StepAfterLandingNotChecked(LAMP, 2, "The server is closed.", AT));

        assertThat(lamp.open()).extracting(lamp::standingOf).containsExactly(new FailedItsCheck(failed), new NotChecked("The server is closed.", AT));
        assertThat(lamp.stepsTickedOnEvidence()).isEmpty();
    }

    @Test
    void opensAStepTheCaptainPutBackAsHisWithTheCheckHeDidNotTake() {
        StepCheck passed = check("passed");

        StepsOfALanding lamp = lampAfter(new StepAfterLandingChecked(LAMP, 1, passed), new StepAfterLandingPutBack(LAMP, 1, passed));

        assertThat(lamp.open()).extracting(StepAfterLanding::number).containsExactly(1, 2);
        assertThat(lamp.standingOf(lamp.steps().getFirst())).isEqualTo(new PutBack(passed));
        assertThat(lamp.stepsTickedOnEvidence()).isEmpty();
    }

    @Test
    void listsNoStepOfTheCaptainOnceChecksTickedThemAll() {
        StepsOfALanding lamp = lampAfter(new StepAfterLandingChecked(LAMP, 1, check("passed")), new StepAfterLandingChecked(LAMP, 2, check("passed")));

        assertThat(lamp.listsAStepOfTheCaptain()).isFalse();
        assertThat(lamp.waitsOnTheCaptain()).isFalse();
    }

    @Test
    void leavesACheckWithThePrimaryUntilItCouldNotBeMadeOrTheCaptainPutItBack() {
        StepCheck failed = check("failed");
        StepCheck passed = check("passed");

        assertThat(checkedLampAfter()).satisfies(StepsOfALandingTest::isThePrimarys);
        assertThat(checkedLampAfter(new StepAfterLandingChecked(LAMP, 1, failed))).satisfies(StepsOfALandingTest::isThePrimarys);
        assertThat(checkedLampAfter(new StepAfterLandingNotChecked(LAMP, 1, "The server is closed.", AT))).satisfies(StepsOfALandingTest::isTheCaptains);
        assertThat(checkedLampAfter(new StepAfterLandingChecked(LAMP, 1, passed), new StepAfterLandingPutBack(LAMP, 1, passed)))
                .satisfies(StepsOfALandingTest::isTheCaptains);
        assertThat(checkedLampAfter(new StepAfterLandingChecked(LAMP, 1, passed)).open()).isEmpty();
    }

    private static StepsOfALanding checkedLampAfter(DomainEvent... since) {
        StepsAfterLandingListed listed = new StepsAfterLandingListed(LAMP, List.of(new WrittenStep(StepKind.CHECK, "`lamp status` -> it burns", List.of())),
                List.of(), List.of());
        return StepsOfALanding.amongEvents(Stream.concat(Stream.of(listed), Stream.of(since)).toList()).getFirst();
    }

    private static void isThePrimarys(StepsOfALanding lamp) {
        assertThat(lamp.openForThePrimary()).hasSize(1);
        assertThat(lamp.openForTheCaptain()).isEmpty();
        assertThat(lamp.stepsOfTheCaptain()).isEmpty();
        assertThat(lamp.waitsOnTheCaptain()).isFalse();
    }

    private static void isTheCaptains(StepsOfALanding lamp) {
        assertThat(lamp.openForThePrimary()).isEmpty();
        assertThat(lamp.openForTheCaptain()).hasSize(1);
        assertThat(lamp.stepsOfTheCaptain()).hasSize(1);
        assertThat(lamp.waitsOnTheCaptain()).isTrue();
    }

    private static StepsOfALanding lampAfter(DomainEvent... since) {
        List<DomainEvent> events = Stream.concat(Stream.of(listed(LAMP, "Run the simulator script.", "Restart the gateway.")), Stream.of(since)).toList();
        return StepsOfALanding.amongEvents(events).getFirst();
    }

    private static StepCheck check(String verdict) {
        return StepCheck.reported("simulate --harbour", "0 ships aground", verdict, AT);
    }

    private static StepsAfterLandingListed listed(TaskId task, String... steps) {
        return new StepsAfterLandingListed(task, List.of(steps).stream().map(WrittenStep::unmarked).toList(), List.of(), List.of());
    }
}
