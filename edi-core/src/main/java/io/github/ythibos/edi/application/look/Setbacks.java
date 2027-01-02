package io.github.ythibos.edi.application.look;

import java.util.Set;

import io.github.ythibos.edi.adapter.store.LoggedEvent;

final class Setbacks {

    static final Set<String> EVENTS = Set.of("StatusReported", "WorkerDied", "LostInOutage", "WorkerLaunchFailed", "WorkerAskedToTrust",
            "DeferredLaunchFailed", "BranchDeliveryFailed", "ChangeNotApplied", "CleanupRefused", "RecoveryFailed", "TicketUpdateRefused");
    private static final String FAILED = "failed";

    private Setbacks() {
    }

    static boolean isOne(LoggedEvent event) {
        return EVENTS.contains(event.type()) && (!event.type().equals("StatusReported") || FAILED.equals(event.payload().path("state").asString("")));
    }

    static String detailOf(LoggedEvent event) {
        return switch (event.type()) {
            case "StatusReported" -> event.payload().path("text").asString("");
            case "WorkerDied", "LostInOutage" -> event.payload().path("cause").asString("");
            case "WorkerAskedToTrust" -> "Claude Code asks whether to trust " + event.payload().path("directory").asString("");
            case "CleanupRefused" -> String.join("; ", event.payload().path("findings").valueStream().map(finding -> finding.asString("")).toList());
            default -> event.payload().path("because").asString("");
        };
    }
}
