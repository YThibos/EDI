package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

class CallTicksDroppedMigrationTest {

    @TempDir
    private Path directory;

    @Test
    void dropsTheTableOfTheTicksOnMergedRequestsAnsweredDecisionsAndBoardsAndKeepsWhatWaitsOnTheCaptain() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("55").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        jdbc.sql("insert into task (id, kind, title, stage, notes, created_at) values ('fit-lamp', 'ship', 'Fit the lamp', 'working', '', '2026-11-20T09:00:00Z')")
                .update();
        jdbc.sql("insert into call_tick (call, ticked_at) values ('D58', '2026-11-20T09:00:00Z')").update();

        Flyway.configure().dataSource(store).load().migrate();

        assertThat(tablesOf(jdbc)).doesNotContain("call_tick").contains("task", "decision", "board", "delivery");
        assertThat(jdbc.sql("select count(*) from task").query(Integer.class).single()).isEqualTo(1);
    }

    private static List<String> tablesOf(JdbcClient jdbc) {
        return jdbc.sql("select name from sqlite_master where type = 'table'").query(String.class).list();
    }
}
