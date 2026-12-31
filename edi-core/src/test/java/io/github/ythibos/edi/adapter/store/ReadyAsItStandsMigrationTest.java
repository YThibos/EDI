package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.task.TaskId;

class ReadyAsItStandsMigrationTest {

    private static final String RECORDED = "2026-12-20T09:00:00Z";

    @TempDir
    private Path directory;

    private JdbcClient jdbc;
    private DataSource store;

    @BeforeEach
    void storeTwoRequestsBeforeTheirLabelsWereRead() throws IOException {
        store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("59").load().migrate();
        jdbc = JdbcClient.create(store);
        delivered("fit-lamp", 5, true, "passed");
        delivered("tune-horn", 6, false, "failed");
    }

    @Test
    void keepsTheChecksOfEachRequestAndTakesOneOutOfDraftAsSeenSo() {
        Flyway.configure().dataSource(store).load().migrate();

        DeliveryStore deliveries = new DeliveryStore(jdbc);
        assertThat(deliveries.of(new TaskId("fit-lamp"))).hasValueSatisfying(draft -> {
            assertThat(draft.checks()).isEqualTo(HeadChecks.PASSED);
            assertThat(draft.labels()).isEmpty();
            assertThat(draft.seenOutOfDraft()).isFalse();
        });
        assertThat(deliveries.of(new TaskId("tune-horn"))).hasValueSatisfying(ready -> {
            assertThat(ready.checks()).isEqualTo(HeadChecks.FAILED);
            assertThat(ready.seenOutOfDraft()).isTrue();
        });
        assertThat(deliveries.of(new TaskId("tune-horn"))).map(Delivery::checksSkipped).contains(false);
        assertThat(jdbc.sql("update delivery set checks = 'skipped'").update()).isEqualTo(2);
        assertThat(jdbc.sql("pragma foreign_key_check").query((row, _) -> row.getString(1)).list()).isEmpty();
    }

    private void delivered(String task, int number, boolean draft, String checks) {
        jdbc.sql("insert into task (id, kind, title, stage, notes, created_at) values (:task, 'ship', 'Work', 'delivered', '', :at)")
                .param("task", task).param("at", RECORDED).update();
        jdbc.sql("""
                        insert into delivery (task_id, provider, host, path, number, url, draft, head_commit, checks, mergeability, state, recorded_at, observed_at)
                        values (:task, 'gitlab', 'forge.example.org', 'team/harness', :number, :url, :draft, '2222', :checks, 'mergeable', 'open', :at, :at)""")
                .param("task", task).param("number", number)
                .param("url", "https://forge.example.org/team/harness/-/merge_requests/" + number)
                .param("draft", draft ? 1 : 0).param("checks", checks).param("at", RECORDED).update();
    }
}
