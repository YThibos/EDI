package io.github.ythibos.edi.application.tracker;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.tracker.TicketWalk;

@Component
public class WalkTicket {

    private final JiraProjects projects;
    private final Trackers trackers;

    public WalkTicket(JiraProjects projects, Trackers trackers) {
        this.projects = projects;
        this.trackers = trackers;
    }

    public TicketWalk.Arrived walk(WorkKey key, String state) {
        ProjectEntry project = projects.keyedBy(key.project());
        return trackers.serving(project).walk(key, state).arrivedAt(key, state);
    }
}
