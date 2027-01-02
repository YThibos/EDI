package io.github.ythibos.edi.adapter.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.health.CoreMeters;
import io.github.ythibos.edi.domain.event.DomainEvent.ExchangeMessageArrived;
import io.github.ythibos.edi.domain.exchange.MessageName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public class WakeStore {

    private static final String SELECT_WAKES = "select number, kind, task_id, worker_id, detail, moment, raised_at, delivered_to from wake ";

    private final JdbcClient store;
    private final CoreMeters meters;

    public WakeStore(JdbcClient store, CoreMeters meters) {
        this.store = store;
        this.meters = meters;
    }

    void enqueue(long eventSequence, Wake wake, Instant at) {
        store.sql("""
                        insert into wake (event_sequence, kind, task_id, worker_id, detail, moment, raised_at)
                        values (:event, :kind, :task, :worker, :detail, :moment, :raised)""")
                .param("event", eventSequence)
                .param("kind", wake.kind().word())
                .param("task", Columns.textOf(wake.task()))
                .param("worker", Columns.textOf(wake.worker()))
                .param("detail", wake.detail())
                .param("moment", Columns.text(wake.moment()))
                .param("raised", Columns.text(at))
                .update();
    }

    public List<QueuedWake> unacknowledged() {
        return wakes(store.sql(SELECT_WAKES + "where acknowledged_at is null order by number"));
    }

    public List<QueuedWake> awaitingDeliveryTo(UUID session) {
        return wakes(store.sql(SELECT_WAKES + """
                where acknowledged_at is null and offered_to is null and (delivered_to is null or delivered_to <> :session)
                order by number""").param("session", session.toString()));
    }

    public List<WakeKind> kindsOf(List<Long> numbers) {
        return numbers.isEmpty() ? List.of()
                : store.sql("select kind from wake where number in (:numbers)").param("numbers", numbers)
                        .query((row, _) -> WakeKind.named(row.getString("kind"))).list();
    }

    public void offer(List<QueuedWake> wakes, UUID stream) {
        wakes.forEach(wake -> store.sql("update wake set offered_to = :stream where number = :number")
                .param("stream", stream.toString())
                .param("number", wake.number())
                .update());
    }

    public void withdraw(List<QueuedWake> wakes) {
        wakes.forEach(wake -> store.sql("update wake set offered_to = null where number = :number")
                .param("number", wake.number())
                .update());
    }

    public void withdrawOffersTo(UUID stream) {
        store.sql("update wake set offered_to = null where offered_to = :stream").param("stream", stream.toString()).update();
    }

    public void printed(List<Long> numbers, UUID stream, UUID session, Instant at) {
        numbers.forEach(number -> store.sql("""
                        update wake set delivered_to = :session, delivered_at = :at, offered_to = null
                        where number = :number and offered_to = :stream
                        returning raised_at""")
                .param("session", session.toString())
                .param("at", Columns.text(at))
                .param("number", number)
                .param("stream", stream.toString())
                .query((row, _) -> Columns.instant(row.getString("raised_at")))
                .optional()
                .ifPresent(raised -> {
                    meters.wakePrinted(Duration.between(raised, at));
                    acknowledgeWhatSupersedes(number, at);
                }));
    }

    public void acknowledgeActedOn(TaskId task, Instant at) {
        acknowledged(store.sql("""
                        update wake set acknowledged_at = :at
                        where acknowledged_at is null and delivered_to is not null and task_id = :task
                        returning delivered_at""")
                .param("task", task.value()), at);
    }

    public void settleEvery(WakeKind kind, Instant at) {
        store.sql("update wake set acknowledged_at = :at, offered_to = null where acknowledged_at is null and kind = :kind")
                .param("at", Columns.text(at))
                .param("kind", kind.word())
                .update();
    }

    public void settleEvery(WakeKind kind, TaskId task, Instant at) {
        store.sql("update wake set acknowledged_at = :at, offered_to = null where acknowledged_at is null and kind = :kind and task_id = :task")
                .param("at", Columns.text(at))
                .param("kind", kind.word())
                .param("task", task.value())
                .update();
    }

    public void settleTheArrivalOf(MessageName message, Instant at) {
        store.sql("""
                        update wake set acknowledged_at = :at, offered_to = null
                        where acknowledged_at is null and kind in (:information, :replyWanted)
                          and event_sequence in (select sequence from event where type = :arrived and json_extract(payload, '$.name') = :name)""")
                .param("at", Columns.text(at))
                .param("information", WakeKind.EXCHANGE_MESSAGE.word())
                .param("replyWanted", WakeKind.EXCHANGE_REPLY_WANTED.word())
                .param("arrived", ExchangeMessageArrived.class.getSimpleName())
                .param("name", message.value())
                .update();
    }

    public void acknowledgeDeliveredTo(UUID session, Instant at) {
        acknowledged(store.sql("update wake set acknowledged_at = :at where acknowledged_at is null and delivered_to = :session returning delivered_at")
                .param("session", session.toString()), at);
    }

    private void acknowledgeWhatSupersedes(long number, Instant at) {
        acknowledged(store.sql("""
                        update wake set acknowledged_at = :at
                        where acknowledged_at is null and delivered_to is not null and number < :number
                          and task_id = (select task_id from wake where number = :number)
                        returning delivered_at""")
                .param("number", number), at);
    }

    private void acknowledged(StatementSpec acknowledgement, Instant at) {
        acknowledgement.param("at", Columns.text(at))
                .query((row, _) -> Columns.instant(row.getString("delivered_at")))
                .list()
                .forEach(printed -> meters.wakeAcknowledged(Duration.between(printed, at)));
    }

    private List<QueuedWake> wakes(StatementSpec query) {
        return query.query((row, _) -> queued(row)).list();
    }

    private static QueuedWake queued(ResultSet row) throws SQLException {
        String worker = row.getString("worker_id");
        String deliveredTo = row.getString("delivered_to");
        String task = row.getString("task_id");
        Wake wake = new Wake(WakeKind.named(row.getString("kind")), task == null ? null : new TaskId(task),
                worker == null ? null : WorkerId.parse(worker), row.getString("detail"), Columns.instant(row.getString("moment")));
        return new QueuedWake(row.getLong("number"), wake, Columns.instant(row.getString("raised_at")),
                deliveredTo == null ? null : UUID.fromString(deliveredTo));
    }

    public record QueuedWake(long number, Wake wake, Instant raisedAt, UUID deliveredTo) {
    }
}
