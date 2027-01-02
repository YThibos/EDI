package io.github.ythibos.edi.testing;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

import io.github.ythibos.edi.adapter.store.WakeStore.QueuedWake;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.TurnKind;
import io.github.ythibos.edi.domain.status.StatusState;

public final class WakeNotifications {

    private static final String TASK = "fit-lamp";

    private final TestHome home;

    private WakeNotifications(TestHome home) {
        this.home = home;
    }

    public static WakeNotifications aboutANewTaskOn(TestHome home) {
        home.addTask().add(Intakes.ship(TASK, "Fit the lamp"), Actor.PRIMARY);
        return new WakeNotifications(home);
    }

    public String of(TurnKind... kinds) {
        for (TurnKind kind : kinds) {
            raiseAWakeOf(kind);
        }
        List<QueuedWake> waiting = home.wakes().unacknowledged();
        return naming(waiting.subList(waiting.size() - kinds.length, waiting.size()));
    }

    private void raiseAWakeOf(TurnKind kind) {
        WorkEvents lamp = WorkEvents.of(home, TASK);
        switch (kind) {
            case WORKER_NEEDS_YOU -> lamp.reported(StatusState.BLOCKED, "lamp", "1. The lamp is missing.\n2. The ladder is short.");
            case WORKER_DONE -> lamp.reported(StatusState.DONE, null, "The lamp is fitted.");
            case OTHER_NEWS -> lamp.merged();
            case UPKEEP -> lamp.reachedItsUsageLimitUntil(Duration.ofHours(1));
            case TYPED, FOLLOW_UP -> throw new IllegalArgumentException("No wake starts a turn of the kind " + kind.word() + ".");
        }
    }

    private static String naming(List<QueuedWake> wakes) {
        return "<task-notification>\n<task-id>b1</task-id>\n<summary>Monitor event: \"EDI wake stream\"</summary>\n<event>EDI wake: " + wakes.size()
                + " waiting.\n" + wakes.stream().map(queued -> queued.number() + ". " + queued.wake().detail()).collect(Collectors.joining("\n"))
                + "\nFleet: no open decisions, 1 task in flight, 0 on the outage hold list.</event>\n</task-notification>";
    }
}
