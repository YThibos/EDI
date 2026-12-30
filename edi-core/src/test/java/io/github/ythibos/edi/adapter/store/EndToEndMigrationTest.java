package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.TokenUsage;

class EndToEndMigrationTest {

    private static final String LAUNCHED = "2026-12-20T09:00:00Z";
    private static final String REPORTED = "2026-12-20T09:20:00Z";
    private static final ValidationId VALIDATION = new ValidationId(1);
    private static final UUID SESSION = UUID.fromString("7c1f6f0e-52a4-4a83-9f6e-0a6f3a3f6f11");

    @TempDir
    private Path directory;

    private JdbcClient jdbc;
    private DataSource store;

    @BeforeEach
    void storeAReviewedValidationBeforeEndToEndSessions() throws IOException {
        store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("58").load().migrate();
        jdbc = JdbcClient.create(store);
        jdbc.sql("insert into task (id, kind, title, stage, notes, created_at) values ('fit-lamp', 'ship', 'Fit the lamp', 'working', '', :at)")
                .param("at", LAUNCHED).update();
        jdbc.sql("""
                        insert into validation (id, task_id, head_commit, target_branch, base_commit, intent, role, outcome, started_at)
                        values (1, 'fit-lamp', '2222', 'main', '1111', 'Fit the lamp.', 'record', 'running', :at)""")
                .param("at", LAUNCHED).update();
        jdbc.sql("insert into validation_stage (validation_id, position, name, state) values (1, 1, 'Verify', 'running')").update();
        jdbc.sql("""
                        insert into validation_reviewer (validation_id, round, session_id, login, tmux_socket, server_pid, server_started_at, window_id,
                                                         pane_pid, launched_at, token_hash, rules_commit, input_tokens, cache_read_tokens,
                                                         cache_write_tokens, output_tokens, refused_stops, reported_at, ended_at)
                        values (1, 1, :session, 'default', 'edi', 42, :at, '@1', 43, :at, 'digest', '3333', 1, 2, 3, 4, 1, :reported, :reported)""")
                .param("session", SESSION.toString()).param("at", LAUNCHED).param("reported", REPORTED).update();
    }

    @Test
    void keepsEachReviewerAsTheOneThatReadAndGivesNoValidationAnEndToEndSession() {
        Flyway.configure().dataSource(store).load().migrate();

        Reviewer kept = new ReviewerStore(jdbc).latestOf(VALIDATION, ReviewerKind.READER).orElseThrow();
        assertThat(kept.session()).isEqualTo(SESSION);
        assertThat(kept.rulesCommit()).isEqualTo("3333");
        assertThat(kept.tokens()).isEqualTo(new TokenUsage(1, 2, 3, 4));
        assertThat(kept.refusedStops()).isOne();
        assertThat(kept.reportedAt()).isEqualTo(Instant.parse(REPORTED));
        assertThat(new ReviewerStore(jdbc).latestOf(VALIDATION, ReviewerKind.END_TO_END)).isEmpty();
        assertThat(jdbc.sql("select end_to_end from validation_stage").query(Integer.class).list()).containsExactly(0);
        assertThat(jdbc.sql("pragma foreign_key_check").query((row, _) -> row.getString(1)).list()).isEqualTo(List.of());
    }
}
