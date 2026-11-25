package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.task.TaskId;

class DeliveredHeadMigrationTest {

    private static final String BEFORE = "2026-11-24T09:00:00Z";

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

        Flyway.configure().dataSource(store).load().migrate();
        DeliveryStore deliveries = new DeliveryStore(jdbc);

        assertThat(deliveredHeadOf(deliveries, "fit-lamp")).isEqualTo("head-of-1");
        assertThat(deliveredHeadOf(deliveries, "hang-shade")).isEqualTo("head-of-2");
        assertThat(deliveredHeadOf(deliveries, "wire-socket")).isNull();
        assertThat(deliveredHeadOf(deliveries, "oil-hinge")).isNull();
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

    private static String deliveredHeadOf(DeliveryStore deliveries, String task) {
        return deliveries.of(new TaskId(task)).orElseThrow().deliveredHead();
    }
}
