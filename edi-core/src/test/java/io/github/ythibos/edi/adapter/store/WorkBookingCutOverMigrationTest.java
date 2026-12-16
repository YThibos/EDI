package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.task.TaskId;

class WorkBookingCutOverMigrationTest {

    private static final Instant AT = Instant.parse("2026-12-15T09:00:00Z");

    @TempDir
    private Path directory;

    @Test
    void leavesEveryEventLoggedBeforeTheCoreBookedBeforeTheCutOverAndEveryLaterOneAfterIt() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("50").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        LoggedEvent fitLamp = loggedDispatchOf(jdbc, "fit-lamp");
        LoggedEvent hangShade = loggedDispatchOf(jdbc, "hang-shade");

        Flyway.configure().dataSource(store).load().migrate();
        LoggedEvent oilHinge = loggedDispatchOf(jdbc, "oil-hinge");
        WorkBookingCutOver cutOver = new WorkBookingCutOver(jdbc);

        assertThat(cutOver.precedes(fitLamp)).isFalse();
        assertThat(cutOver.precedes(hangShade)).isFalse();
        assertThat(cutOver.precedes(oilHinge)).isTrue();
    }

    @Test
    void precedesEveryEventOfAStoreThatStartedEmpty() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);

        assertThat(new WorkBookingCutOver(jdbc).precedes(loggedDispatchOf(jdbc, "fit-lamp"))).isTrue();
    }

    private static LoggedEvent loggedDispatchOf(JdbcClient jdbc, String task) {
        jdbc.sql("insert into task (id, kind, title, stage, notes, created_at) values (:task, 'ship', :task, 'working', '', :at)")
                .param("task", task)
                .param("at", AT.toString())
                .update();
        long sequence = jdbc.sql("insert into event (at, actor, type, task_id, payload) values (:at, 'CORE', 'TaskDispatched', :task, '{}') returning sequence")
                .param("at", AT.toString())
                .param("task", task)
                .query((row, _) -> row.getLong(1))
                .single();
        return new LoggedEvent(sequence, AT, Actor.CORE, "TaskDispatched", new TaskId(task), null);
    }
}
