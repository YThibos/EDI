package io.github.ythibos.edi.domain.plan;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.testing.PlanFixtures;

class PlanStandingsTest {

    private static final Map<Integer, TaskStage> HALFWAY = Map.of(1, TaskStage.RETIRED, 2, TaskStage.LANDED, 3, TaskStage.WORKING, 4, TaskStage.CHANGING);

    @Test
    void isUnderwayOnceASliceStartedAndAnotherIsStillToFinish() {
        PlanStandings halfway = PlanFixtures.lightTheHarbour(6, HALFWAY);

        assertThat(halfway.isUnderway()).isTrue();
    }

    @Test
    void isNotUnderwayBeforeItsFirstSliceStarts() {
        PlanStandings untouched = PlanFixtures.lightTheHarbour(6, Map.of());

        assertThat(untouched.isUnderway()).isFalse();
    }

    @Test
    void isNotUnderwayOnceEverySliceHasLandedOrBeenDropped() {
        PlanStandings finished = PlanFixtures.lightTheHarbour(3, Map.of(1, TaskStage.RETIRED, 2, TaskStage.LANDED, 3, TaskStage.DROPPED));

        assertThat(finished.isUnderway()).isFalse();
    }

    @Test
    void countsTheSlicesThatLandedAndNamesTheOnesWorking() {
        PlanStandings halfway = PlanFixtures.lightTheHarbour(6, HALFWAY);

        assertThat(halfway.landed()).isEqualTo(2);
        assertThat(halfway.workingSlices()).containsExactly(3, 4);
    }

    @Test
    void namesTheFirstSliceStillQueuedAsTheNextOne() {
        PlanStandings halfway = PlanFixtures.lightTheHarbour(6, HALFWAY);

        assertThat(halfway.nextSlice()).hasValueSatisfying(next -> assertThat(next.slice().number()).isEqualTo(5));
    }

    @Test
    void hasNoNextSliceWhenNoneIsQueued() {
        PlanStandings nothingQueued = PlanFixtures.lightTheHarbour(2, Map.of(1, TaskStage.RETIRED, 2, TaskStage.WORKING));

        assertThat(nothingQueued.nextSlice()).isEmpty();
    }

    @Test
    void countsSlicesByStageWithLandedAndRetiredTogether() {
        PlanStandings halfway = PlanFixtures.lightTheHarbour(6, HALFWAY);

        assertThat(halfway.slicesByStage()).containsExactly(Map.entry("queued", 2L), Map.entry("working", 1L), Map.entry("changing", 1L),
                Map.entry("landed", 2L));
    }
}
