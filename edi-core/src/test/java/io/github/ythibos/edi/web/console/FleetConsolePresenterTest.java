package io.github.ythibos.edi.web.console;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.ythibos.edi.application.fleet.FleetView;
import io.github.ythibos.edi.application.fleet.FleetView.WorkerInView;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.primary.PrimaryWait;
import io.github.ythibos.edi.domain.primary.PrimaryWait.Sighting;
import io.github.ythibos.edi.domain.statusline.ContextUse;
import io.github.ythibos.edi.domain.statusline.UsageReading;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.worker.DeathCause;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerHealth;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.testing.FakeWorkerRuntime;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.console.ConsoleFleet.ContextShown;
import io.github.ythibos.edi.web.console.ConsoleFleet.Meter;
import io.github.ythibos.edi.web.console.ConsoleFleet.PrimaryShown;
import io.github.ythibos.edi.web.console.ConsoleFleet.StateShown;
import io.github.ythibos.edi.web.console.ConsoleFleet.Tile;
import io.github.ythibos.edi.web.console.ConsoleFleet.UsageShown;

class FleetConsolePresenterTest {

    private static final Instant SEEN_AT = Instant.parse("2026-10-15T09:00:00Z");
    private static final Instant EARLIER = SEEN_AT.minus(Duration.ofMinutes(5));
    private static final PrimaryWait LIVE = new PrimaryWait(Sighting.FOLLOWING, EARLIER, 1);
    private static final Route HIGH_EFFORT = new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH);

    private final FleetConsolePresenter presenter = new FleetConsolePresenter();

    @Test
    void showsAWorkersTileWithItsRouteAndItsHighContextMarked() {
        assertThat(tileOf(HIGH_EFFORT, new WorkerHealth.Busy(EARLIER), Optional.of(new ContextUse(81)))).isEqualTo(new Tile("fit-lamp#1", "fit-lamp", "HRN-3",
                "Work on fit-lamp", new StateShown("busy", "since", EARLIER, null), "claude-opus-5-5", "high", new ContextShown(81, true),
                List.of("The lamp is lit")));
    }

    @Test
    void leavesAContextOfEightyPercentUnmarkedAndAnUnknownContextAndEffortOut() {
        Tile atEighty = tileOf(HIGH_EFFORT, new WorkerHealth.Busy(EARLIER), Optional.of(new ContextUse(80)));
        Tile unknown = tileOf(new Route(new ModelId("claude-haiku-5-5"), null), new WorkerHealth.Busy(EARLIER), Optional.empty());

        assertThat(atEighty.context()).isEqualTo(new ContextShown(80, false));
        assertThat(unknown.context()).isNull();
        assertThat(unknown.effort()).isNull();
    }

    @ParameterizedTest
    @MethodSource
    void namesEveryStateOfAWorker(WorkerHealth health, StateShown shown) {
        assertThat(tileOf(HIGH_EFFORT, health, Optional.empty()).state()).isEqualTo(shown);
    }

    static Stream<Arguments> namesEveryStateOfAWorker() {
        return Stream.of(
                Arguments.of(new WorkerHealth.Starting(EARLIER), new StateShown("starting", "since", EARLIER, null)),
                Arguments.of(new WorkerHealth.Idle(EARLIER), new StateShown("idle", "since", EARLIER, null)),
                Arguments.of(new WorkerHealth.Waiting(SEEN_AT), new StateShown("waiting", "until", SEEN_AT, null)),
                Arguments.of(new WorkerHealth.LimitParked(new UsageLimit("session limit", SEEN_AT)), new StateShown("usage limit", "until", SEEN_AT, null)),
                Arguments.of(new WorkerHealth.LimitParked(new UsageLimit("session limit", null)), new StateShown("usage limit", null, null, null)),
                Arguments.of(new WorkerHealth.ContextFull(EARLIER), new StateShown("context full", "since", EARLIER, null)),
                Arguments.of(new WorkerHealth.StoppedOnAnError(new ErrorStop(EARLIER, "overloaded")), new StateShown("error", "since", EARLIER, "overloaded")),
                Arguments.of(new WorkerHealth.Stopped(EARLIER), new StateShown("stopped", "at", EARLIER, null)),
                Arguments.of(new WorkerHealth.LaunchFailed(EARLIER), new StateShown("launch failed", "at", EARLIER, null)),
                Arguments.of(new WorkerHealth.Finished(), new StateShown("finished", null, null, null)),
                Arguments.of(new WorkerHealth.Dead(DeathCause.WINDOW_CLOSED), new StateShown("dead", null, null, "its window closed")));
    }

    @Test
    void marksAMissingWaitOnlyWhileATaskIsInFlight() {
        assertThat(primaryOf(LIVE)).isEqualTo(new PrimaryShown(true, "following", EARLIER, 1, false));
        assertThat(primaryOf(new PrimaryWait(Sighting.WAITING_ONCE, EARLIER, 1))).isEqualTo(new PrimaryShown(true, "once", EARLIER, 1, false));
        assertThat(primaryOf(new PrimaryWait(Sighting.MISSING, null, 2))).isEqualTo(new PrimaryShown(true, "none", null, 2, true));
        assertThat(primaryOf(new PrimaryWait(Sighting.MISSING, null, 0))).isEqualTo(new PrimaryShown(true, "none", null, 0, false));
        assertThat(primaryOf(new PrimaryWait(Sighting.NO_PRIMARY, null, 2))).isEqualTo(new PrimaryShown(false, "none", null, 2, true));
    }

    @Test
    void marksTheUsageOutdatedOnceItsReadingIsOlderThanTenMinutes() {
        ManualClock clock = new ManualClock(SEEN_AT);
        Instant reset = SEEN_AT.plus(Duration.ofHours(2));
        UsageReading reading = new UsageReading(Optional.of(limit(28, reset)), Optional.of(limit(72, null)), SEEN_AT);
        clock.advance(Duration.ofMinutes(10));
        UsageShown atTenMinutes = usageAt(clock.now(), Optional.of(reading));
        clock.advance(Duration.ofSeconds(1));

        assertThat(atTenMinutes).isEqualTo(new UsageShown(SEEN_AT, false, new Meter(28, reset, false), new Meter(72, null, false)));
        assertThat(usageAt(clock.now(), Optional.of(reading)).outdated()).isTrue();
        assertThat(usageAt(clock.now(), Optional.empty())).isNull();
    }

    @Test
    void marksALimitEndedOnceItsOwnResetHasPassedWhileTheReadingIsStillFresh() {
        ManualClock clock = new ManualClock(SEEN_AT);
        Instant fiveHourReset = SEEN_AT.plus(Duration.ofMinutes(5));
        Instant weeklyReset = SEEN_AT.plus(Duration.ofDays(3));
        UsageReading reading = new UsageReading(Optional.of(limit(85, fiveHourReset)), Optional.of(limit(72, weeklyReset)), SEEN_AT);
        clock.advance(Duration.ofMinutes(5).minusSeconds(1));
        UsageShown beforeTheReset = usageAt(clock.now(), Optional.of(reading));
        clock.advance(Duration.ofSeconds(1));

        assertThat(beforeTheReset).isEqualTo(new UsageShown(SEEN_AT, false, new Meter(85, fiveHourReset, false), new Meter(72, weeklyReset, false)));
        assertThat(usageAt(clock.now(), Optional.of(reading)))
                .isEqualTo(new UsageShown(SEEN_AT, false, new Meter(85, fiveHourReset, true), new Meter(72, weeklyReset, false)));
    }

    private Tile tileOf(Route route, WorkerHealth health, Optional<ContextUse> context) {
        Task task = WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3");
        Worker worker = Worker.launched(WorkerId.first(task.id()), new UUID(0, 1), CategoryId.IMPLEMENTATION, route, new FakeWorkerRuntime().openWindow(),
                new WorkerLaunch(LaunchKind.DISPATCH, EARLIER, null, LoginName.DEFAULT));
        WorkerInView inView = new WorkerInView(worker, task, health, context, List.of("The lamp is lit"));
        return shown(new FleetView(SEEN_AT, List.of(inView), LIVE, Optional.empty())).workers().getFirst();
    }

    private PrimaryShown primaryOf(PrimaryWait wait) {
        return shown(new FleetView(SEEN_AT, List.of(), wait, Optional.empty())).primary();
    }

    private UsageShown usageAt(Instant now, Optional<UsageReading> reading) {
        return shown(new FleetView(now, List.of(), LIVE, reading)).usage();
    }

    private ConsoleFleet shown(FleetView fleet) {
        return presenter.present(fleet, ManualClock.UTC);
    }

    private static io.github.ythibos.edi.domain.statusline.UsageLimit limit(int used, Instant resetsAt) {
        return new io.github.ythibos.edi.domain.statusline.UsageLimit(used, Optional.ofNullable(resetsAt));
    }
}
