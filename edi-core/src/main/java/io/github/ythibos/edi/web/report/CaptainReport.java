package io.github.ythibos.edi.web.report;

import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.presence.UnreadableCalendar;
import io.github.ythibos.edi.domain.worker.HeavyRuns;
import io.github.ythibos.edi.web.UnwrittenAnswers;

public record CaptainReport(FleetSnapshot fleet, ReportWidth width, Presence presence, UnreadableCalendar unreadableCalendar,
        HeavyRuns heavyRunsAtOnce, UnwrittenAnswers.Recent unwrittenAnswers) {

    public boolean showsThePresence() {
        return !presence.isPresent() || presence.demoUntil() != null;
    }

    public boolean showsTheUnreadableCalendar() {
        return unreadableCalendar != null;
    }

    public boolean showsTheHeavyRunsAtOnce() {
        return heavyRunsAtOnce != null;
    }

    public boolean showsTheUnwrittenAnswers() {
        return unwrittenAnswers != null;
    }
}
