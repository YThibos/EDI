package io.github.ythibos.edi.adapter.tracker;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.store.WorkKeySequenceStore;
import io.github.ythibos.edi.application.port.Tracker;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.project.ProjectKey;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.tracker.ProjectTicket;
import io.github.ythibos.edi.domain.tracker.SprintPlacement;
import io.github.ythibos.edi.domain.tracker.Ticket;
import io.github.ythibos.edi.domain.tracker.TicketContext;
import io.github.ythibos.edi.domain.tracker.TicketDraft;
import io.github.ythibos.edi.domain.tracker.TicketWalk;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.tracker.Worklog;

@Component
public class EdiNativeTracker implements Tracker {

    private final WorkKeySequenceStore sequences;

    public EdiNativeTracker(WorkKeySequenceStore sequences) {
        this.sequences = sequences;
    }

    @Override
    public TrackerKind kind() {
        return TrackerKind.EDI;
    }

    @Override
    public List<Ticket> findExisting(TicketContext context) {
        return List.of();
    }

    @Override
    public WorkKey create(TicketDraft draft) {
        return sequences.next(draft.project());
    }

    @Override
    @SuppressWarnings("java:S1186") // an EDI-native key is the whole ticket, and the task itself carries its title and notes
    public void fill(WorkKey key, TicketDraft draft) {
    }

    @Override
    @SuppressWarnings("java:S1186") // an EDI-native key is the whole ticket, and the repository holds its story
    public void describe(WorkKey key, String description) {
    }

    @Override
    public Ticket verified(WorkKey key) {
        return Ticket.keyedOnly(key);
    }

    @Override
    public Optional<String> browseAddressOf(WorkKey key) {
        return Optional.empty();
    }

    @Override
    public Optional<Ticket> found(WorkKey key) {
        return Optional.of(verified(key));
    }

    @Override
    public TicketWalk walk(WorkKey key, String target) {
        throw NoWorkflow.refusedFor(kind());
    }

    @Override
    public List<ProjectTicket> ticketsOf(ProjectKey project) {
        throw NoWorkflow.refusedFor(kind());
    }

    @Override
    public SprintPlacement addToCurrentSprint(WorkKey key) {
        return new SprintPlacement.Untracked();
    }

    @Override
    @SuppressWarnings("java:S1186") // the task records its draft's address, and an EDI-native key has nowhere else to hold it
    public void link(WorkKey key, String title, String url) {
    }

    @Override
    public void book(WorkKey key, Worklog worklog) {
        throw new Refusal(Rule.TRACKER_CONFIGURED, key + " is an EDI-native key, which holds no worklog; its time books on the machine's tooling ticket.");
    }
}
