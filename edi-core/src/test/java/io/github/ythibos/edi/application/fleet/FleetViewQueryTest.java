package io.github.ythibos.edi.application.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.fleet.FleetView.WorkerInView;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.statusline.ClaudeSessionStatus;
import io.github.ythibos.edi.domain.statusline.ContextUse;
import io.github.ythibos.edi.domain.statusline.SessionTokens;
import io.github.ythibos.edi.domain.statusline.UsageLimit;
import io.github.ythibos.edi.domain.statusline.UsageReading;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerHealth;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class FleetViewQueryTest {

    private static final Optional<UsageLimit> FIVE_HOURS = Optional.of(new UsageLimit(28, Optional.of(Instant.parse("2026-10-15T14:10:00Z"))));
    private static final Optional<UsageLimit> WEEK = Optional.of(new UsageLimit(72, Optional.empty()));

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHome() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
    }

    @Test
    void showsEachWorkerWithItsTaskHealthContextAndTheLastLinesOfItsPane() {
        Worker lamp = serving("fit-lamp", "HRN-3");
        home.runtime().showsInThePane(List.of("The lamp is lit", "", ""));
        home.drawStatusLine().forAWorker(lamp.id(), using(OptionalInt.of(84)), directory);

        assertThat(home.fleetView().view().workers()).singleElement().isEqualTo(new WorkerInView(lamp, home.tasks().get(lamp.id().task()),
                new WorkerHealth.Starting(TestHome.START), Optional.of(new ContextUse(84)), List.of("The lamp is lit")));
    }

    @Test
    void knowsNoContextBeforeAWorkersFirstReadingNorAfterAReadingWithoutOne() {
        Worker lamp = serving("fit-lamp", "HRN-3");
        Optional<ContextUse> beforeAnyReading = onlyWorkerInView().context();
        home.drawStatusLine().forAWorker(lamp.id(), using(OptionalInt.of(84)), directory);
        Optional<ContextUse> read = onlyWorkerInView().context();
        home.drawStatusLine().forAWorker(lamp.id(), using(OptionalInt.empty()), directory);

        assertThat(beforeAnyReading).isEmpty();
        assertThat(read).contains(new ContextUse(84));
        assertThat(onlyWorkerInView().context()).isEmpty();
    }

    @Test
    void showsADeadWorkerWithoutReadingItsPane() {
        serving("fit-lamp", "HRN-3");
        home.runtime().closeEveryWindow();

        WorkerInView lamp = onlyWorkerInView();

        assertThat(lamp.health().isDead()).isTrue();
        assertThat(lamp.lastLines()).isEmpty();
        assertThat(home.runtime().mirrors()).isZero();
    }

    @Test
    void showsAFinishedWorkerWhoseWindowClosedWithoutLines() {
        Worker lamp = serving("fit-lamp", "HRN-3");
        home.workers().update(lamp.stopRequested(TestHome.START));
        home.runtime().closeEveryWindow();

        assertThat(onlyWorkerInView().health()).isEqualTo(new WorkerHealth.Stopped(TestHome.START));
        assertThat(onlyWorkerInView().lastLines()).isEmpty();
    }

    @Test
    void keepsTheOtherTilesWhenOneWindowClosesDuringItsCapture() {
        Worker lamp = serving("fit-lamp", "HRN-3");
        Worker horn = serving("tune-horn", "HRN-4");
        home.runtime().showsInThePane(List.of("All is well"));
        home.runtime().closesDuringItsCapture(lamp.window());

        assertThat(home.fleetView().view().workers()).extracting(WorkerInView::worker, WorkerInView::lastLines)
                .containsExactlyInAnyOrder(tuple(lamp, List.of()), tuple(horn, List.of("All is well")));
    }

    @Test
    void keepsThePrimarysLatestUsageReadingThroughALineWithoutLimits() {
        assertThat(home.fleetView().view().usage()).isEmpty();
        home.drawStatusLine().forThePrimary(limitedTo(FIVE_HOURS, WEEK), directory);
        Instant readAt = home.clock().now();
        home.clock().advance(Duration.ofMinutes(11));
        home.drawStatusLine().forThePrimary(limitedTo(Optional.empty(), Optional.empty()), directory);

        FleetView fleet = home.fleetView().view();

        assertThat(fleet.usage()).contains(new UsageReading(FIVE_HOURS, WEEK, readAt));
        assertThat(fleet.seenAt()).isEqualTo(readAt.plus(Duration.ofMinutes(11)));
    }

    @Test
    void takesNoUsageFromAWorkerWhichMayRunOnAnotherLogin() {
        Worker lamp = serving("fit-lamp", "HRN-3");

        home.drawStatusLine().forAWorker(lamp.id(), limitedTo(FIVE_HOURS, WEEK), directory);

        assertThat(home.fleetView().view().usage()).isEmpty();
    }

    @Test
    void readsThePrimarysWaitFromTheSourceEdiHealthReads() {
        serving("fit-lamp", "HRN-3");

        FleetView fleet = home.fleetView().view();

        assertThat(fleet.primaryWait()).isEqualTo(home.primaryWaits().current());
        assertThat(fleet.primaryWait().needsAWait()).isTrue();
    }

    private Worker serving(String task, String key) {
        return WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip(task, "harness", key), CategoryId.IMPLEMENTATION);
    }

    private WorkerInView onlyWorkerInView() {
        return home.fleetView().view().workers().getFirst();
    }

    private static ClaudeSessionStatus using(OptionalInt context) {
        return new ClaudeSessionStatus(Optional.empty(), Optional.empty(), context, new SessionTokens(0, 0, 0), Optional.empty(), Optional.empty());
    }

    private static ClaudeSessionStatus limitedTo(Optional<UsageLimit> fiveHours, Optional<UsageLimit> week) {
        return new ClaudeSessionStatus(Optional.empty(), Optional.empty(), OptionalInt.empty(), new SessionTokens(0, 0, 0), fiveHours, week);
    }
}
