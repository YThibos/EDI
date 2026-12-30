package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.authority.Authorisation;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.task.TaskId;

class DoItYourselfMigrationTest {

    private static final UUID SESSION = UUID.fromString("5e55a1a0-0000-4000-8000-000000000433");
    private static final String BEFORE = "2026-12-20T09:00:00Z";
    private static final TaskId LAMP = new TaskId("fit-lamp");

    @TempDir
    private Path directory;

    @Test
    void keepsTheWordsHeardBeforeTheMigrationAndRecordsAWordToDoOneTaskWithoutAWorkerAndTheTaskThePrimaryTook() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("51").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        storeTheWordsHeardBefore(jdbc);

        Flyway.configure().dataSource(store).load().migrate();
        CaptainWordStore words = new CaptainWordStore(jdbc);
        Instant now = Instant.parse("2026-12-21T09:00:00Z");
        words.save(new Authorisation(SESSION, LAMP, null, CaptainWordAct.DO_IT_YOURSELF, "Fit the lamp yourself.", now), 1);
        words.save(new Authorisation(SESSION, null, null, CaptainWordAct.DO_IT_YOURSELF, "Tidy my shell profile yourself.", now), 2);
        PrimaryTaskStore primaryTasks = new PrimaryTaskStore(jdbc);
        primaryTasks.taken(LAMP, now);

        assertThat(words.heardIn(SESSION)).extracting(Authorisation::verbatim, Authorisation::act).containsExactly(
                tuple("Go ahead with the lamp.", null),
                tuple("Run the lamp at xhigh.", CaptainWordAct.EFFORT_ABOVE_HIGH),
                tuple("Fit the lamp yourself.", CaptainWordAct.DO_IT_YOURSELF),
                tuple("Tidy my shell profile yourself.", CaptainWordAct.DO_IT_YOURSELF));
        assertThat(primaryTasks.holds(LAMP)).isTrue();
        assertThat(primaryTasks.holds(new TaskId("fit-door"))).isFalse();
    }

    private static void storeTheWordsHeardBefore(JdbcClient jdbc) {
        jdbc.sql("insert into primary_session (session_id, started_at) values (:session, :at)").param("session", SESSION.toString()).param("at", BEFORE)
                .update();
        jdbc.sql("insert into task (id, kind, title, stage, notes, created_at) values ('fit-lamp', 'ship', 'Fit the lamp', 'queued', '', :at)")
                .param("at", BEFORE).update();
        jdbc.sql("insert into captain_word (session_id, task_id, verbatim, said_at) values (:session, 'fit-lamp', 'Go ahead with the lamp.', :at)")
                .param("session", SESSION.toString()).param("at", BEFORE).update();
        jdbc.sql("""
                        insert into captain_word (session_id, task_id, act, verbatim, said_at)
                        values (:session, 'fit-lamp', 'effort-above-high', 'Run the lamp at xhigh.', :at)""")
                .param("session", SESSION.toString()).param("at", BEFORE).update();
    }
}
