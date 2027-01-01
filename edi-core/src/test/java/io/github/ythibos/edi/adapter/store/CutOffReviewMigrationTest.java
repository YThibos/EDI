package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.TokenUsage;

class CutOffReviewMigrationTest {

    private static final String LAUNCHED = "2026-12-20T09:00:00Z";
    private static final ValidationId VALIDATION = new ValidationId(1);
    private static final UUID SESSION = UUID.fromString("7c1f6f0e-52a4-4a83-9f6e-0a6f3a3f6f11");

    @TempDir
    private Path directory;

    @Test
    void keepsEachReviewerAsTheFirstAttemptThatNothingCutOff() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("62").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        storeAValidationInItsReview(jdbc);

        Flyway.configure().dataSource(store).load().migrate();

        Reviewer kept = new ReviewerStore(jdbc).latestOf(VALIDATION, ReviewerKind.READER).orElseThrow();
        assertThat(kept.session()).isEqualTo(SESSION);
        assertThat(kept.attempt()).isEqualTo(Reviewer.FIRST_ATTEMPT);
        assertThat(kept.wasCutOff()).isFalse();
        assertThat(kept.isReviewing()).isTrue();
        assertThat(kept.tokens()).isEqualTo(new TokenUsage(1, 2, 3, 4));
        assertThat(jdbc.sql("pragma foreign_key_check").query((row, _) -> row.getString(1)).list()).isEmpty();
    }

    private static void storeAValidationInItsReview(JdbcClient jdbc) {
        jdbc.sql("insert into task (id, kind, title, stage, notes, created_at) values ('fit-lamp', 'ship', 'Fit the lamp', 'working', '', :at)")
                .param("at", LAUNCHED).update();
        jdbc.sql("""
                        insert into validation (id, task_id, head_commit, target_branch, base_commit, intent, role, outcome, started_at)
                        values (1, 'fit-lamp', '2222', 'main', '1111', 'Fit the lamp.', 'record', 'running', :at)""")
                .param("at", LAUNCHED).update();
        jdbc.sql("insert into validation_stage (validation_id, position, name, state) values (1, 1, 'Review', 'running')").update();
        jdbc.sql("""
                        insert into validation_reviewer (validation_id, kind, round, session_id, login, tmux_socket, server_pid, server_started_at,
                                                         window_id, pane_pid, launched_at, token_hash, rules_commit, input_tokens, cache_read_tokens,
                                                         cache_write_tokens, output_tokens, refused_stops)
                        values (1, 'review', 1, :session, 'default', 'edi', 42, :at, '@1', 43, :at, 'digest', '3333', 1, 2, 3, 4, 1)""")
                .param("session", SESSION.toString()).param("at", LAUNCHED).update();
    }
}
