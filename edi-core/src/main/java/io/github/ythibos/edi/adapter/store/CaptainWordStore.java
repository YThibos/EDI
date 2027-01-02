package io.github.ythibos.edi.adapter.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.authority.Authorisation;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class CaptainWordStore {

    private static final String STILL_STANDING = " and voided_at is null";

    private final JdbcClient store;

    public CaptainWordStore(JdbcClient store) {
        this.store = store;
    }

    public void save(Authorisation word, Integer message) {
        store.sql("insert into captain_word (session_id, task_id, plan_key, act, verbatim, said_at, message_number)"
                        + " values (:session, :task, :plan, :act, :verbatim, :said, :message)")
                .param("session", word.session().toString())
                .param("task", Columns.textOf(word.task()))
                .param("plan", Columns.textOf(word.plan()))
                .param("act", word.isGeneral() ? null : word.act().word())
                .param("verbatim", word.verbatim())
                .param("said", Columns.text(word.saidAt()))
                .param("message", message)
                .update();
    }

    public void voidWordsCited(UUID session, List<NotTypedMessage> messages, Instant at) {
        messages.forEach(message -> store.sql("update captain_word set voided_at = :at where session_id = :session and voided_at is null"
                        + " and (message_number = :number or message_number is null"
                        + " and (verbatim = :whole or instr(char(10) || :whole || char(10), char(10) || verbatim || char(10)) > 0))")
                .param("at", Columns.text(at))
                .param("session", session.toString())
                .param("number", message.number())
                .param("whole", message.wholeText())
                .update());
    }

    public List<Authorisation> heardIn(UUID session) {
        return store.sql("select session_id, task_id, plan_key, act, verbatim, said_at from captain_word where session_id = :session"
                        + STILL_STANDING + " order by number")
                .param("session", session.toString())
                .query((row, _) -> authorisation(row))
                .list();
    }

    public List<Authorisation> onThePlan(WorkKey plan) {
        return store.sql("select session_id, task_id, plan_key, act, verbatim, said_at from captain_word where plan_key = :plan"
                        + STILL_STANDING + " order by number")
                .param("plan", plan.toString())
                .query((row, _) -> authorisation(row))
                .list();
    }

    public List<Authorisation> onTheTask(TaskId task) {
        return store.sql("select session_id, task_id, plan_key, act, verbatim, said_at from captain_word where task_id = :task"
                        + STILL_STANDING + " order by number")
                .param("task", task.value())
                .query((row, _) -> authorisation(row))
                .list();
    }

    private static Authorisation authorisation(ResultSet row) throws SQLException {
        String task = row.getString("task_id");
        String plan = row.getString("plan_key");
        String act = row.getString("act");
        return new Authorisation(UUID.fromString(row.getString("session_id")), task == null ? null : new TaskId(task),
                plan == null ? null : WorkKey.parse(plan), act == null ? null : CaptainWordAct.recordableForAWord(act), row.getString("verbatim"),
                Columns.instant(row.getString("said_at")));
    }
}
