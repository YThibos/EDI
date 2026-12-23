package io.github.ythibos.edi.web.console;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.fleet.FleetView;
import io.github.ythibos.edi.application.fleet.FleetView.WorkerInView;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.primary.PrimaryWait;
import io.github.ythibos.edi.domain.statusline.ContextUse;
import io.github.ythibos.edi.domain.statusline.UsageLimit;
import io.github.ythibos.edi.domain.statusline.UsageReading;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.worker.WorkerHealth;
import io.github.ythibos.edi.web.console.ConsoleFleet.ContextShown;
import io.github.ythibos.edi.web.console.ConsoleFleet.Meter;
import io.github.ythibos.edi.web.console.ConsoleFleet.PrimaryShown;
import io.github.ythibos.edi.web.console.ConsoleFleet.StateShown;
import io.github.ythibos.edi.web.console.ConsoleFleet.Tile;
import io.github.ythibos.edi.web.console.ConsoleFleet.UsageShown;

@Component
public class FleetConsolePresenter {

    public ConsoleFleet present(FleetView fleet, ZoneId zone) {
        return new ConsoleFleet(
                fleet.seenAt(),
                zone.getId(),
                fleet.workers().stream().map(FleetConsolePresenter::tile).toList(),
                primary(fleet.primaryWait()),
                fleet.usage().map(reading -> usage(reading, fleet.seenAt())).orElse(null));
    }

    private static Tile tile(WorkerInView shown) {
        Intake intake = shown.task().intake();
        Route route = shown.worker().route();
        return new Tile(
                shown.worker().id().toString(),
                shown.task().id().value(),
                intake.workKey() == null ? null : intake.workKey().toString(),
                intake.titleAfterItsKey(),
                state(shown.health()),
                route.model().toString(),
                route.namesAnEffort() ? route.effort().word() : null,
                shown.context().map(FleetConsolePresenter::context).orElse(null),
                shown.lastLines());
    }

    private static StateShown state(WorkerHealth health) {
        return switch (health) {
            case WorkerHealth.Starting starting -> StateShown.since("starting", starting.since());
            case WorkerHealth.Busy busy -> StateShown.since("busy", busy.since());
            case WorkerHealth.Idle idle -> StateShown.since("idle", idle.since());
            case WorkerHealth.Waiting waiting -> StateShown.until("waiting", waiting.until());
            case WorkerHealth.LimitParked parked -> StateShown.until("usage limit", parked.limit().resetsAt());
            case WorkerHealth.ContextFull full -> StateShown.since("context full", full.since());
            case WorkerHealth.StoppedOnAnError stopped -> StateShown.since("error", stopped.stop().endedAt()).because(stopped.stop().error());
            case WorkerHealth.Stopped stopped -> StateShown.at("stopped", stopped.at());
            case WorkerHealth.LaunchFailed failed -> StateShown.at("launch failed", failed.at());
            case WorkerHealth.Finished _ -> StateShown.timeless("finished", null);
            case WorkerHealth.Dead dead -> StateShown.timeless("dead", dead.cause().sentence());
        };
    }

    private static ContextShown context(ContextUse use) {
        return new ContextShown(use.percentage(), use.isHigh());
    }

    private static PrimaryShown primary(PrimaryWait wait) {
        return new PrimaryShown(wait.sighting() != PrimaryWait.Sighting.NO_PRIMARY, waitWord(wait.sighting()), wait.since(), wait.tasksInFlight(),
                wait.needsAWait());
    }

    private static String waitWord(PrimaryWait.Sighting sighting) {
        return switch (sighting) {
            case FOLLOWING -> "following";
            case WAITING_ONCE -> "once";
            case MISSING, NO_PRIMARY -> "none";
        };
    }

    private static UsageShown usage(UsageReading reading, Instant now) {
        return new UsageShown(reading.readAt(), reading.isOutdatedAt(now), meter(reading.fiveHourLimit(), now), meter(reading.weeklyLimit(), now));
    }

    private static Meter meter(Optional<UsageLimit> named, Instant now) {
        return named.map(limit -> new Meter(limit.usedPercentage(), limit.resetsAt().orElse(null), limit.hasEndedAt(now))).orElse(null);
    }
}
