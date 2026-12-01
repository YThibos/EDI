package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.adapter.health.CoreMeters;
import io.github.ythibos.edi.domain.task.StageReached;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import tools.jackson.databind.json.JsonMapper;

class DeliveredHeadMigrationTest {

    private static final String BEFORE = "2026-11-24T09:00:00Z";
    private static final String STEERED = "2026-11-24T10:00:00Z";

    @TempDir
    private Path directory;

    @Test
    void takesTheHeadOfEveryDeliveredOrReadyTasksOpenRequestAsItsDeliveredHeadAndNoOtherRequestsHead() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("39").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        storeRequestOf(jdbc, "fit-lamp", "delivered", 1);
        storeRequestOf(jdbc, "hang-shade", "ready", 2);
        storeRequestOf(jdbc, "wire-socket", "working", 3);
        storeRequestOf(jdbc, "oil-hinge", "changing", 4);
        storeWorkerOf(jdbc, "fit-lamp", 1, "done", "accepted");
        storeWorkerOf(jdbc, "hang-shade", 1, "failed", null);
        storeWorkerOf(jdbc, "hang-shade", 2, "done", "accepted");

        Flyway.configure().dataSource(store).load().migrate();
        DeliveryStore deliveries = new DeliveryStore(jdbc);

        assertThat(stageOf(jdbc, "fit-lamp")).isEqualTo("delivered");
        assertThat(stageOf(jdbc, "hang-shade")).isEqualTo("ready");
        assertThat(stagesOf(jdbc, "fit-lamp")).isEmpty();
        assertThat(stagesOf(jdbc, "hang-shade")).isEmpty();
        assertThat(deliveredHeadOf(deliveries, "fit-lamp")).isEqualTo("head-of-1");
        assertThat(deliveredHeadOf(deliveries, "hang-shade")).isEqualTo("head-of-2");
        assertThat(deliveredHeadOf(deliveries, "wire-socket")).isNull();
        assertThat(deliveredHeadOf(deliveries, "oil-hinge")).isNull();
    }

    @Test
    void movesEveryDeliveredOrReadyTaskWithAMessageWaitingToChangingWithAStageEventAndNoDeliveredHead() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("39").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        storeRequestOf(jdbc, "fit-lamp", "delivered", 1);
        storeRequestOf(jdbc, "hang-shade", "ready", 2);
        storeRequestOf(jdbc, "oil-hinge", "delivered", 3);
        storeRequestOf(jdbc, "wire-socket", "working", 4);
        storeMessageOf(jdbc, "fit-lamp", null);
        storeMessageOf(jdbc, "hang-shade", null);
        storeMessageOf(jdbc, "oil-hinge", BEFORE);
        storeMessageOf(jdbc, "wire-socket", null);
        jdbc.sql("insert into event (at, actor, type, task_id, payload) values (:at, 'primary', 'SteerSent', 'fit-lamp', '{}')").param("at", STEERED)
                .update();

        Flyway.configure().dataSource(store).load().migrate();
        DeliveryStore deliveries = new DeliveryStore(jdbc);

        assertThat(stageOf(jdbc, "fit-lamp")).isEqualTo("changing");
        assertThat(stageOf(jdbc, "hang-shade")).isEqualTo("changing");
        assertThat(stageOf(jdbc, "oil-hinge")).isEqualTo("delivered");
        assertThat(stageOf(jdbc, "wire-socket")).isEqualTo("working");
        assertThat(stagesOf(jdbc, "fit-lamp")).extracting(StageReached::at, StageReached::stage, StageReached::reason)
                .containsExactly(tuple(Instant.parse(STEERED), TaskStage.CHANGING, "a steer was sent"));
        assertThat(stagesOf(jdbc, "hang-shade")).extracting(StageReached::at, StageReached::stage, StageReached::reason)
                .containsExactly(tuple(Instant.parse(BEFORE), TaskStage.CHANGING, "a steer was sent"));
        assertThat(stagesOf(jdbc, "oil-hinge")).isEmpty();
        assertThat(stagesOf(jdbc, "wire-socket")).isEmpty();
        assertThat(deliveredHeadOf(deliveries, "fit-lamp")).isNull();
        assertThat(deliveredHeadOf(deliveries, "hang-shade")).isNull();
        assertThat(deliveredHeadOf(deliveries, "oil-hinge")).isEqualTo("head-of-3");
    }

    @ParameterizedTest
    @CsvSource({
            "working, its worker is back at work",
            "resolved, its worker is back at work",
            "failed, its worker reported failed",
            "blocked, its worker is blocked",
            "needs-decision, its worker asks a question",
            "paused, its worker paused"
    })
    void movesEveryDeliveredOrReadyTaskWhoseWorkerWithdrewItsDoneToChangingWithTheReasonItsStatusGives(String status, String reason) throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("39").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        storeRequestOf(jdbc, "fit-lamp", "delivered", 1);
        storeRequestOf(jdbc, "hang-shade", "ready", 2);
        storeWorkerOf(jdbc, "fit-lamp", 1, "done", "accepted");
        storeWorkerOf(jdbc, "fit-lamp", 2, status, null);
        storeWorkerOf(jdbc, "hang-shade", 1, status, null);

        Flyway.configure().dataSource(store).load().migrate();
        DeliveryStore deliveries = new DeliveryStore(jdbc);

        assertThat(stageOf(jdbc, "fit-lamp")).isEqualTo("changing");
        assertThat(stageOf(jdbc, "hang-shade")).isEqualTo("changing");
        assertThat(stagesOf(jdbc, "fit-lamp")).extracting(StageReached::at, StageReached::stage, StageReached::reason)
                .containsExactly(tuple(Instant.parse(BEFORE), TaskStage.CHANGING, reason));
        assertThat(stagesOf(jdbc, "hang-shade")).extracting(StageReached::stage, StageReached::reason)
                .containsExactly(tuple(TaskStage.CHANGING, reason));
        assertThat(deliveredHeadOf(deliveries, "fit-lamp")).isNull();
        assertThat(deliveredHeadOf(deliveries, "hang-shade")).isNull();
    }

    private static void storeRequestOf(JdbcClient jdbc, String task, String stage, int number) {
        jdbc.sql("insert into task (id, kind, title, stage, notes, created_at) values (:task, 'ship', :task, :stage, '', :at)")
                .param("task", task).param("stage", stage).param("at", BEFORE).update();
        jdbc.sql("""
                        insert into delivery (task_id, provider, host, path, number, url, draft, head_commit, state, recorded_at, observed_at)
                        values (:task, 'github', 'github.com', 'example-owner/harness', :number, :url, 0, :head, 'open', :at, :at)""")
                .param("task", task).param("number", number).param("url", "https://github.com/example-owner/harness/pull/" + number)
                .param("head", "head-of-" + number).param("at", BEFORE).update();
    }

    private static void storeMessageOf(JdbcClient jdbc, String task, String acknowledgedAt) {
        jdbc.sql("""
                        insert into inbox_message (task_id, number, body, created_at, received_at, acknowledged_at)
                        values (:task, 1, 'Fit the brass cap as well.', :at, :at, :acknowledged)""")
                .param("task", task).param("at", BEFORE).param("acknowledged", acknowledgedAt).update();
    }

    private static void storeWorkerOf(JdbcClient jdbc, String task, int incarnation, String status, String doneCheck) {
        String id = task + "-" + incarnation;
        jdbc.sql("""
                        insert into worker (id, task_id, incarnation, session_id, launch_kind, category, model, token_hash, tmux_socket, server_pid,
                                            server_started_at, window_id, pane_pid, activity, activity_at, launched_at, status_state, status_at, done_check)
                        values (:id, :task, :incarnation, :id, 'dispatch', 'implementation', 'claude-opus-5-5', :id, 'edi', 42,
                                :at, '@1', 43, 'idle', :at, :at, :status, :at, :doneCheck)""")
                .param("id", id).param("task", task).param("incarnation", incarnation).param("status", status).param("at", BEFORE)
                .param("doneCheck", doneCheck).update();
    }

    private static String stageOf(JdbcClient jdbc, String task) {
        return jdbc.sql("select stage from task where id = :task").param("task", task).query(String.class).single();
    }

    private static List<StageReached> stagesOf(JdbcClient jdbc, String task) {
        return new EventLog(jdbc, new JsonMapper(), new WakeStore(jdbc, new CoreMeters(new SimpleMeterRegistry())), _ -> { }).stagesOf(new TaskId(task));
    }

    private static String deliveredHeadOf(DeliveryStore deliveries, String task) {
        return deliveries.of(new TaskId(task)).orElseThrow().deliveredHead();
    }
}
