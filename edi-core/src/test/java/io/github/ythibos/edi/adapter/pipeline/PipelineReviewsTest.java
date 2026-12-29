package io.github.ythibos.edi.adapter.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

import io.github.ythibos.edi.application.port.Pipeline.ValidatedBranch;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.PipelineFinding;
import io.github.ythibos.edi.domain.delivery.PipelineReview;
import tools.jackson.databind.json.JsonMapper;

class PipelineReviewsTest {

    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");
    private static final JsonMapper JSON = new JsonMapper();

    @TempDir
    private Path directory;

    private Path state;
    private Path clone;
    private Path copy;

    @BeforeEach
    void createThePipelineState() throws IOException, SQLException {
        state = directory.resolve("state.sqlite");
        clone = Files.createDirectories(directory.resolve("projects/harness"));
        copy = Files.createDirectories(directory.resolve("copies/harness/fit-lamp"));
        execute("""
                create table repos (id text primary key, working_path text not null unique);
                create table runs (id text primary key, repo_id text not null, branch text not null, head_sha text not null);
                create table step_results (id text primary key, run_id text not null, step_name text not null);
                create table step_rounds (id text primary key, step_result_id text not null, round integer not null, findings_json text,
                    created_at integer not null, reviewed_head_sha text);
                insert into repos values ('repo', '%s'), ('copy', '%s'), ('other', '/elsewhere');
                insert into runs values ('run-1', 'repo', 'feature/HRN-3', '1111'), ('run-2', 'copy', 'feature/HRN-3', '2222'),
                    ('run-3', 'other', 'feature/HRN-3', '3333');
                insert into step_results values ('r1', 'run-1', 'review'), ('t1', 'run-1', 'test'), ('r2', 'run-2', 'review'), ('r3', 'run-3', 'review');
                insert into step_rounds values
                    ('a', 'r1', 1, '{"findings":[{"id":"review-1","severity":"warning","file":"src/Lamp.java","line":12,"description":"Dim.",'
                        || '"action":"auto-fix"},{"id":"review-2","description":"Which lamp?"}]}', 10, '1111'),
                    ('b', 'r1', 2, '{"findings":[{"id":"review-1"}]}', 20, '1112'),
                    ('c', 't1', 1, '{"findings":[{"id":"test-1"}]}', 10, null),
                    ('d', 'r2', 1, '{"findings":null}', 30, null),
                    ('e', 'r3', 1, '{"findings":[{"id":"x"},{"id":"y"},{"id":"z"}]}', 40, '3333');
                """.formatted(clone.toRealPath(), copy.toRealPath()));
    }

    @Test
    void countsTheReviewRoundsAndTheFindingsOfEachFirstReview() {
        assertThat(PipelineReviews.recordedIn(state, validated(BRANCH), JSON)).contains(new PipelineReview(3, 2));
    }

    @Test
    void keepsTheReviewUnknownWhenThePipelineNeverReviewedTheBranchOrItsStateCannotBeRead() {
        assertThat(PipelineReviews.recordedIn(state, validated(BranchName.parse("feature/HRN-9")), JSON)).isEmpty();
        assertThat(PipelineReviews.recordedIn(directory.resolve("absent.sqlite"), validated(BRANCH), JSON)).isEmpty();
    }

    @Test
    void readsTheFindingsOfTheReviewOfAHeadWhereThePipelineReviewedIt() {
        assertThat(PipelineReviews.findingsAt(state, validated(BRANCH), "1111", JSON)).contains(List.of(
                new PipelineFinding("warning", "src/Lamp.java", 12, "Dim.", "auto-fix"),
                new PipelineFinding(null, null, null, "Which lamp?", null)));
        assertThat(PipelineReviews.findingsAt(state, validated(BRANCH), "1112", JSON)).hasValueSatisfying(findings -> assertThat(findings).hasSize(1));
        assertThat(PipelineReviews.findingsAt(state, validated(BRANCH), "2222", JSON)).contains(List.of());
        assertThat(PipelineReviews.findingsAt(state, validated(BRANCH), "3333", JSON)).isEmpty();
        assertThat(PipelineReviews.findingsAt(directory.resolve("absent.sqlite"), validated(BRANCH), "1111", JSON)).isEmpty();
    }

    private void execute(String statements) throws SQLException {
        SQLiteDataSource database = new SQLiteDataSource();
        database.setUrl("jdbc:sqlite:" + state);
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            for (String sql : statements.split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
        }
    }

    private ValidatedBranch validated(BranchName branch) {
        return new ValidatedBranch(copy, clone, branch);
    }
}
