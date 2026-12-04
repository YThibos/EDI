package io.github.ythibos.edi.application.look;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.CaptainsLookStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.LoggedEvent;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.look.CaptainVisibleChange.Kind;
import io.github.ythibos.edi.domain.look.CaptainsLook;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;

@Service
public class CaptainsDeltaQuery {

    private final CaptainsLookStore looks;
    private final EventLog events;
    private final TaskStore tasks;
    private final TransactionTemplate transaction;

    public CaptainsDeltaQuery(CaptainsLookStore looks, EventLog events, TaskStore tasks, TransactionTemplate transaction) {
        this.looks = looks;
        this.events = events;
        this.tasks = tasks;
        this.transaction = transaction;
    }

    public List<CaptainVisibleChange> sinceTheLastLook() {
        return transaction.execute(_ -> changesAfter(lastLookedAt()));
    }

    private Instant lastLookedAt() {
        return looks.latest().map(CaptainsLook::at).orElse(Instant.EPOCH);
    }

    private List<CaptainVisibleChange> changesAfter(Instant lookedAt) {
        return events.ofTypesSince(CaptainVisibleChange.EVENTS, lookedAt).stream()
                .filter(event -> event.at().isAfter(lookedAt))
                .flatMap(event -> kindOf(event).map(kind -> visibleChange(kind, event)).stream())
                .toList();
    }

    private Optional<Kind> kindOf(LoggedEvent event) {
        return CaptainVisibleChange.kindOf(event).or(() -> reportReadyOf(event));
    }

    private Optional<Kind> reportReadyOf(LoggedEvent event) {
        return CaptainVisibleChange.isAHandOver(event) && isAScout(event.task()) ? Optional.of(Kind.REPORT_READY) : Optional.empty();
    }

    private boolean isAScout(TaskId task) {
        return tasks.get(task).intake().kind() == TaskKind.SCOUT;
    }

    private CaptainVisibleChange visibleChange(Kind kind, LoggedEvent event) {
        return CaptainVisibleChange.of(kind, event, tasks.get(event.task()).intake().title());
    }
}
