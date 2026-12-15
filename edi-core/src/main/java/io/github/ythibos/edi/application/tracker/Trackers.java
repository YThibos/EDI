package io.github.ythibos.edi.application.tracker;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.TrackerSettings;
import io.github.ythibos.edi.adapter.tracker.PlainlyWordedTracker;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.application.port.Tracker;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.tracker.DriftRules;
import io.github.ythibos.edi.domain.tracker.Ticket;
import io.github.ythibos.edi.domain.tracker.TrackedProject;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.tracker.Workflow;

@Component
public class Trackers {

    private final List<Tracker> trackers;
    private final MachineProfile machine;

    public Trackers(List<Tracker> trackers, MachineProfile machine) {
        this.trackers = List.copyOf(trackers);
        this.machine = machine;
    }

    public Tracker serving(ProjectEntry project) {
        requireReachable(project);
        Tracker adapter = adapterOf(project.tracker());
        return publishesTextOutsideEdi(project) ? new PlainlyWordedTracker(adapter) : adapter;
    }

    public Optional<WorkKey> bookedOn(ProjectEntry project, WorkKey key) {
        if (!machine.tracker().isJira()) {
            return Optional.empty();
        }
        return project.tracker().isExternal() ? Optional.of(key) : machine.tracker().toolingTicket();
    }

    public Optional<WorklogTicket> worklogTicketOf(ProjectEntry project, WorkKey key) {
        if (!machine.tracker().isJira()) {
            return Optional.empty();
        }
        return Optional.of(project.tracker().isExternal() ? new WorklogTicket(serving(project), key) : theToolingTicket());
    }

    public Optional<String> browseAddressOf(ProjectEntry project, WorkKey key) {
        if (project.tracker().isExternal() && machine.tracker().kind() != project.tracker()) {
            return Optional.empty();
        }
        return trackers.stream().filter(tracker -> tracker.kind() == project.tracker()).findFirst().flatMap(tracker -> tracker.browseAddressOf(key));
    }

    public TrackedProject tracked(ProjectEntry project) {
        return new TrackedProject(project.project().name(), project.tracker(), project.project().workKeys(), machine.tracker().evergreen());
    }

    public String usualIssueType(ProjectEntry project) {
        return project.tracker().isExternal() ? machine.tracker().issueType() : "";
    }

    public void requireEpicsCanBeSet() {
        machine.tracker().requireEpicLinkField();
    }

    public DriftRules driftRules() {
        return machine.tracker().driftRules();
    }

    public String workingStatus() {
        return machine.tracker().requireWorkingStatus();
    }

    public String readyForReviewStatus() {
        return machine.tracker().requireReadyForReviewStatus();
    }

    public String mergedStatus() {
        return machine.tracker().mergedStatus();
    }

    public Workflow workflow() {
        return machine.tracker().workflow();
    }

    public boolean hasLanded(Ticket ticket) {
        return machine.tracker().isJira() && machine.tracker().workflow().hasReached(ticket.status(), mergedStatus());
    }

    private void requireReachable(ProjectEntry project) {
        if (project.tracker().isExternal() && machine.tracker().kind() != project.tracker()) {
            throw new Refusal(Rule.TRACKER_CONFIGURED, project.project().name() + " books its work on " + project.tracker().word()
                    + ", but this machine's profile names no "
                    + project.tracker().word() + " tracker; register the project with EDI-native keys on this machine.");
        }
    }

    private Tracker adapterOf(TrackerKind kind) {
        return trackers.stream()
                .filter(tracker -> tracker.kind() == kind)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No adapter serves " + kind.word() + " trackers."));
    }

    private boolean publishesTextOutsideEdi(ProjectEntry project) {
        return project.tracker().isExternal() && !project.project().name().isEdiItself();
    }

    private WorklogTicket theToolingTicket() {
        TrackerSettings settings = machine.tracker();
        return new WorklogTicket(new PlainlyWordedTracker(adapterOf(settings.kind())), settings.requireToolingTicket());
    }

    public record WorklogTicket(Tracker tracker, WorkKey key) {
    }
}
