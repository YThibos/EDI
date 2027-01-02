package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.authority.Authorisation;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.dispatch.Deferral;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.NoticeKind;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerNotice;

class SmallerModelMigrationTest {

    private static final UUID SESSION = UUID.fromString("5e55a1a0-0000-4000-8000-000000000546");
    private static final Instant BEFORE = Instant.parse("2027-01-01T09:00:00Z");
    private static final Instant NOW = Instant.parse("2027-01-02T09:00:00Z");
    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    @Test
    void keepsTheWordsAndNoticesRecordedBeforeAndTakesAWordForASmallerModelAndANoticeOfUrgentWorkOnOne() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("63").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        storeTheWordsAndTheNoticeRecordedBefore(jdbc);

        Flyway.configure().dataSource(store).load().migrate();
        CaptainWordStore words = new CaptainWordStore(jdbc);
        words.save(new Authorisation(SESSION, LAMP, null, CaptainWordAct.SMALLER_MODEL, "Sonnet will do for the lamp.", NOW), 3);
        NoticeStore notices = new NoticeStore(jdbc);
        WorkerNotice urgent = new WorkerNotice(NoticeKind.URGENT_ON_A_SMALLER_MODEL, BEFORE);
        notices.notice(WorkerId.first(LAMP), urgent, NOW);

        assertThat(new DispatchStore(jdbc).of(LAMP).orElseThrow().captainsOverride().namesAModel()).isFalse();
        assertThat(new DispatchStore(jdbc).of(new TaskId("fit-horn")).orElseThrow().captainsOverride().namesAModel()).isTrue();
        assertThat(new DispatchStore(jdbc).deferred()).singleElement()
                .satisfies(dispatch -> assertThat(dispatch.deferral()).isEqualTo(Deferral.untilAPlaceComesFree(BEFORE)));
        assertThat(words.onTheTask(LAMP)).extracting(Authorisation::verbatim, Authorisation::act).containsExactly(
                tuple("Run the lamp at xhigh.", CaptainWordAct.EFFORT_ABOVE_HIGH),
                tuple("Sonnet will do for the lamp.", CaptainWordAct.SMALLER_MODEL));
        assertThat(jdbc.sql("select message_number from captain_word order by number").query(Integer.class).list()).isEqualTo(List.of(1, 2, 3));
        assertThat(notices.wasNoticed(WorkerId.first(LAMP), new WorkerNotice(NoticeKind.STALE, BEFORE))).isTrue();
        assertThat(notices.wasNoticed(WorkerId.first(LAMP), urgent)).isTrue();
    }

    private static void storeTheWordsAndTheNoticeRecordedBefore(JdbcClient jdbc) {
        String at = BEFORE.toString();
        jdbc.sql("insert into primary_session (session_id, started_at) values (:session, :at)").param("session", SESSION.toString()).param("at", at).update();
        jdbc.sql("insert into task (id, kind, title, stage, work_key, notes, created_at) values ('fit-lamp', 'ship', 'Fit the lamp', 'working', 'HRN-3', '', :at),"
                        + " ('fit-horn', 'ship', 'Fit the horn', 'queued', 'HRN-4', '', :at)")
                .param("at", at).update();
        jdbc.sql("""
                        insert into captain_word (session_id, task_id, act, verbatim, said_at, message_number, voided_at)
                        values (:session, 'fit-lamp', 'effort-above-high', 'Run the lamp at xhigh.', :at, 1, null),
                               (:session, 'fit-lamp', null, 'A timer said this.', :at, 2, :at)""")
                .param("session", SESSION.toString()).param("at", at).update();
        jdbc.sql("""
                        insert into worker (id, task_id, incarnation, session_id, launch_kind, category, model, effort, token_hash, tmux_socket, server_pid,
                                            server_started_at, window_id, pane_pid, activity, activity_at, launched_at)
                        values ('fit-lamp#1', 'fit-lamp', 1, :session, 'dispatch', 'bugfix', 'claude-sonnet-5-5', 'high', 'digest-1', 'edi', 42,
                                :at, '@1', 43, 'busy', :at, :at)""")
                .param("session", SESSION.toString()).param("at", at).update();
        jdbc.sql("insert into plan (work_key, title, project, report, go, capacity, effort, added_at) values ('HRN-40', 'Light', 'harness', 'r', 'g', 1, 'xhigh', :at)")
                .param("at", at).update();
        jdbc.sql("insert into plan_slice (plan_key, number, task_id, category) values ('HRN-40', 1, 'fit-lamp', 'bugfix')").update();
        storeAnOverriddenDispatch(jdbc, "fit-lamp", "the effort word for the plan HRN-40");
        storeAnOverriddenDispatch(jdbc, "fit-horn", "the captain asked");
        jdbc.sql("update dispatch set deferred_at = :at where task_id = 'fit-horn'").param("at", at).update();
        jdbc.sql("insert into worker_notice (worker_id, kind, since, noticed_at) values ('fit-lamp#1', 'stale', :at, :at)").param("at", at).update();
    }

    private static void storeAnOverriddenDispatch(JdbcClient jdbc, String task, String reason) {
        jdbc.sql("""
                        insert into dispatch (task_id, category, branch, spec, override_model, override_effort, override_reason, requested_at)
                        values (:task, 'bugfix', 'feature/HRN-3', '', 'claude-sonnet-5-5', 'xhigh', :reason, :at)""")
                .param("task", task).param("reason", reason).param("at", BEFORE.toString()).update();
    }
}
