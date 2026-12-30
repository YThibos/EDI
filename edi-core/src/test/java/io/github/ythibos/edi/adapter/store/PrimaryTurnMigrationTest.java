package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.primary.PrimarySession;
import io.github.ythibos.edi.domain.primary.PrimaryTurn;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.primary.PromptId;

class PrimaryTurnMigrationTest {

    private static final Instant STARTED = Instant.parse("2026-12-30T07:00:00Z");
    private static final Instant TURN = Instant.parse("2026-12-30T07:35:49Z");
    private static final UUID TYPED = UUID.randomUUID();
    private static final UUID WOKEN = UUID.randomUUID();

    @TempDir
    private Path directory;

    @Test
    void keepsATurnStoredBeforeTheMigrationTypedOnlyWhenTheCaptainTypedAtOrAfterItsStart() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("57").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        storeASessionInATurn(jdbc, TYPED, TURN, TURN);
        storeASessionInATurn(jdbc, WOKEN, TURN, TURN.minusSeconds(90));

        Flyway.configure().dataSource(store).load().migrate();
        PrimarySessionStore sessions = new PrimarySessionStore(jdbc);

        assertThat(sessions.get(TYPED).orElseThrow().turn()).isEqualTo(new PrimaryTurn(PromptId.UNNAMED, TURN, true, 0, null));
        assertThat(sessions.get(WOKEN).orElseThrow().turn()).isEqualTo(new PrimaryTurn(PromptId.UNNAMED, TURN, false, 0, null));
    }

    @Test
    void keepsThePromptIdAndTheTypeOfTheTurnAcrossARestartOfTheCore() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).load().migrate();
        PrimarySessionStore sessions = new PrimarySessionStore(JdbcClient.create(store));
        PrimarySession typed = PrimarySession.started(TYPED, null, STARTED).promptSubmitted(new Prompt("How is the lamp?", RecordedSource.TYPED_BY_A_PERSON), new PromptId("lamp"), TURN);

        sessions.save(typed);

        assertThat(sessions.get(TYPED).orElseThrow().turn()).isEqualTo(new PrimaryTurn(new PromptId("lamp"), TURN, true, 0, null));
    }

    private static void storeASessionInATurn(JdbcClient jdbc, UUID session, Instant turnStarted, Instant typedAt) {
        jdbc.sql("insert into primary_session (session_id, started_at, turn_started_at, stops_blocked, typed_at) values (:session, :started, :turn, 0, :typed)")
                .param("session", session.toString()).param("started", STARTED.toString()).param("turn", turnStarted.toString())
                .param("typed", typedAt.toString()).update();
    }
}
