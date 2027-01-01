package io.github.ythibos.edi.web.report;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.fleet.FleetSnapshotQuery;
import io.github.ythibos.edi.application.presence.MeetingCalendar;
import io.github.ythibos.edi.application.presence.PresenceQuery;
import io.github.ythibos.edi.application.presence.WindowsSideQuery;
import io.github.ythibos.edi.application.primary.PrimaryHooks;
import io.github.ythibos.edi.application.worker.NoticeHeavyRunsAtOnce;
import io.github.ythibos.edi.web.UnwrittenAnswers;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class ReportController {

    private final FleetSnapshotQuery fleet;
    private final PresenceQuery presence;
    private final MeetingCalendar calendar;
    private final WindowsSideQuery windowsSide;
    private final NoticeHeavyRunsAtOnce heavyRuns;
    private final PrimaryHooks primaryHooks;
    private final UnwrittenAnswers unwrittenAnswers;

    ReportController(FleetSnapshotQuery fleet, PresenceQuery presence, MeetingCalendar calendar, WindowsSideQuery windowsSide,
            NoticeHeavyRunsAtOnce heavyRuns, PrimaryHooks primaryHooks, UnwrittenAnswers unwrittenAnswers) {
        this.fleet = fleet;
        this.presence = presence;
        this.calendar = calendar;
        this.windowsSide = windowsSide;
        this.heavyRuns = heavyRuns;
        this.primaryHooks = primaryHooks;
        this.unwrittenAnswers = unwrittenAnswers;
    }

    @GetMapping("/api/report")
    CaptainReport sitrep(@RequestParam(required = false) Integer paneWidth, Caller caller) {
        CaptainReport sitrep = new CaptainReport(fleet.snapshot(), ReportWidth.forPaneIfKnown(paneWidth), presence.current(),
                calendar.unreadable().orElse(null), heavyRuns.atOnce().orElse(null), unwrittenAnswers.inTheLastDay().orElse(null),
                windowsSide.current().missingPowershell().orElse(null));
        caller.claudeSession().ifPresent(primaryHooks::sitrepShown);
        return sitrep;
    }
}
