package io.github.ythibos.edi.web.report;

import java.util.Optional;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.fleet.FleetSnapshotQuery;
import io.github.ythibos.edi.application.presence.MeetingCalendar;
import io.github.ythibos.edi.application.presence.PresenceQuery;
import io.github.ythibos.edi.application.primary.PrimaryHooks;
import io.github.ythibos.edi.application.primary.TurnItemsQuery;
import io.github.ythibos.edi.application.worker.NoticeHeavyRunsAtOnce;
import io.github.ythibos.edi.domain.report.Turn;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class ReportController {

    private final FleetSnapshotQuery fleet;
    private final PresenceQuery presence;
    private final MeetingCalendar calendar;
    private final NoticeHeavyRunsAtOnce heavyRuns;
    private final TurnItemsQuery turnItems;
    private final PrimaryHooks primaryHooks;

    ReportController(FleetSnapshotQuery fleet, PresenceQuery presence, MeetingCalendar calendar, NoticeHeavyRunsAtOnce heavyRuns, TurnItemsQuery turnItems,
            PrimaryHooks primaryHooks) {
        this.fleet = fleet;
        this.presence = presence;
        this.calendar = calendar;
        this.heavyRuns = heavyRuns;
        this.turnItems = turnItems;
        this.primaryHooks = primaryHooks;
    }

    @GetMapping("/api/report")
    CaptainReport sitrep(@RequestParam(required = false) Integer paneWidth, Caller caller) {
        Optional<UUID> session = caller.claudeSession();
        CaptainReport sitrep = new CaptainReport(fleet.snapshot(), itemsRecordedIn(session), ReportWidth.forPaneIfKnown(paneWidth), presence.current(),
                calendar.unreadable().orElse(null), heavyRuns.atOnce().orElse(null));
        session.ifPresent(primaryHooks::sitrepShown);
        return sitrep;
    }

    private Turn itemsRecordedIn(Optional<UUID> session) {
        return session.map(turnItems::recordedIn).orElse(Turn.NONE);
    }
}
