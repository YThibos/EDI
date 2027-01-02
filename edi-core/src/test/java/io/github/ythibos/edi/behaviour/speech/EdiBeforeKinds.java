package io.github.ythibos.edi.behaviour.speech;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.store.StoreFile;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.testing.TestHome;

record EdiBeforeKinds(Path home, JdbcClient store) {

    private static final String KNEW_A_TURN_AS_TYPED_OR_NOT = "64";

    static EdiBeforeKinds in(Path home) throws IOException {
        DataSource store = StoreFile.disposableAt(new EdiHome(home).store());
        Flyway.configure().dataSource(store).target(KNEW_A_TURN_AS_TYPED_OR_NOT).load().migrate();
        return new EdiBeforeKinds(home, JdbcClient.create(store));
    }

    void tookATypedMessage(UUID session, PromptId turn) {
        store.sql("""
                        insert into primary_session (session_id, started_at, claimed_at, turn_started_at, turn_prompt_id, turn_typed, stops_blocked, typed_at)
                        values (:session, :at, :at, :at, :turn, 1, 0, :at)""")
                .param("session", session.toString()).param("turn", turn.value()).param("at", TestHome.START.toString()).update();
    }
}
