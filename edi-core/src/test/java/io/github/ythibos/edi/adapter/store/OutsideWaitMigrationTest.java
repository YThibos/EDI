package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.task.Hold;
import io.github.ythibos.edi.domain.task.HoldUntil;
import io.github.ythibos.edi.domain.task.TaskId;

class OutsideWaitMigrationTest {

    private static final String SET_AT = "2026-12-20T09:00:00Z";

    @TempDir
    private Path directory;

    @Test
    void keepsEveryHoldAndStoresWhomAWaitOutsideWaitsOn() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("53").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        jdbc.sql("insert into task (id, kind, title, stage, notes, created_at) values ('fit-lamp', 'ship', 'Fit the lamp', 'queued', '', :at)")
                .param("at", SET_AT).update();
        hold(jdbc, "deferral", "after the storm", "2026-11-01");
        hold(jdbc, "approval", "the lamp's budget", null);

        Flyway.configure().dataSource(store).load().migrate();
        jdbc.sql("insert into task_hold (task_id, kind, party, why, set_at) values ('fit-lamp', 'outside', 'the harbour board', 'the permit', :at)")
                .param("at", SET_AT).update();

        assertThat(new TaskStore(jdbc).get(new TaskId("fit-lamp")).holds().held()).containsExactly(
                new Hold.Deferral("after the storm", HoldUntil.day(LocalDate.of(2026, 11, 1)), Instant.parse(SET_AT)),
                new Hold.Approval("the lamp's budget", HoldUntil.captainsWord(), Instant.parse(SET_AT)),
                new Hold.OutsideWait("the harbour board", "the permit", Instant.parse(SET_AT)));
        assertThat(jdbc.sql("pragma foreign_key_check").query((row, _) -> row.getString(1)).list()).isEqualTo(List.of());
        assertThatThrownBy(() -> jdbc.sql("update task_hold set party = null where kind = 'outside'").update()).hasMessageContaining("CHECK constraint failed");
        assertThatThrownBy(() -> jdbc.sql("update task_hold set party = 'the harbour board' where kind = 'deferral'").update())
                .hasMessageContaining("CHECK constraint failed");
    }

    private static void hold(JdbcClient jdbc, String kind, String why, String until) {
        jdbc.sql("insert into task_hold (task_id, kind, why, until, set_at) values ('fit-lamp', :kind, :why, :until, :at)")
                .param("kind", kind).param("why", why).param("until", until).param("at", SET_AT).update();
    }
}
