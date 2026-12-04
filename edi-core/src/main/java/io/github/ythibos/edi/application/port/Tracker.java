package io.github.ythibos.edi.application.port;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.project.ProjectKey;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.tracker.ProjectTicket;
import io.github.ythibos.edi.domain.tracker.SprintPlacement;
import io.github.ythibos.edi.domain.tracker.Ticket;
import io.github.ythibos.edi.domain.tracker.TicketContext;
import io.github.ythibos.edi.domain.tracker.TicketDraft;
import io.github.ythibos.edi.domain.tracker.TicketMove;
import io.github.ythibos.edi.domain.tracker.TicketWalk;
import io.github.ythibos.edi.domain.tracker.TrackerKind;

public interface Tracker {

    TrackerKind kind();

    List<Ticket> findExisting(TicketContext context);

    WorkKey create(TicketDraft draft);

    void fill(WorkKey key, TicketDraft draft);

    void describe(WorkKey key, String description);

    Ticket verified(WorkKey key);

    Optional<Ticket> found(WorkKey key);

    Optional<String> browseAddressOf(WorkKey key);

    TicketMove transition(WorkKey key, String target);

    TicketWalk walk(WorkKey key, String target);

    List<ProjectTicket> ticketsOf(ProjectKey project);

    SprintPlacement addToCurrentSprint(WorkKey key);

    void link(WorkKey key, String title, String url);
}
