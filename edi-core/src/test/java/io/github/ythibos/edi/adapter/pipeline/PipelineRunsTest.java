package io.github.ythibos.edi.adapter.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

import io.github.ythibos.edi.application.port.Pipeline.ValidatedBranch;
import io.github.ythibos.edi.domain.branch.BranchName;

class PipelineRunsTest {

    private static final BranchName BRANCH = BranchName.parse("feature/HRN-3");

    @TempDir
    private Path directory;

    private Path state;
    private ValidatedBranch validated;

    @BeforeEach
    void recordRunsOfTheCopyItsCloneAndAnotherRepository() throws IOException, SQLException {
        state = directory.resolve("state.sqlite");
        Path clone = Files.createDirectories(directory.resolve("projects/harness"));
        Path copy = Files.createDirectories(directory.resolve("copies/harness/fit-lamp"));
        validated = new ValidatedBranch(copy, clone, BRANCH);
        execute("create table repos (id text primary key, working_path text not null unique)",
                "create table runs (id text primary key, repo_id text not null, branch text not null, created_at integer not null)",
                "insert into repos values ('clone', '" + clone.toRealPath() + "'), ('copy', '" + copy.toRealPath() + "'), ('other', '/elsewhere')",
                "insert into runs values ('run-1', 'clone', 'feature/HRN-3', 10), ('run-2', 'copy', 'feature/HRN-3', 20), ('run-3', 'copy', 'feature/HRN-4', 30),"
                        + " ('run-4', 'other', 'feature/HRN-3', 40)");
    }

    @Test
    void namesTheLatestRunOfTheBranchInItsCopyOrItsClone() {
        assertThat(PipelineRuns.latestRecordedIn(state, validated)).contains("run-2");
    }

    @Test
    void namesNoRunWithoutOneOrWithoutAReadableState() throws IOException {
        Path unreadable = Files.writeString(directory.resolve("broken.sqlite"), "not a database");

        assertThat(PipelineRuns.latestRecordedIn(state, new ValidatedBranch(validated.copy(), validated.projectClone(), BranchName.parse("feature/HRN-9")))).isEmpty();
        assertThat(PipelineRuns.latestRecordedIn(directory.resolve("absent.sqlite"), validated)).isEmpty();
        assertThat(PipelineRuns.latestRecordedIn(unreadable, validated)).isEmpty();
    }

    private void execute(String... statements) throws SQLException {
        SQLiteDataSource database = new SQLiteDataSource();
        database.setUrl("jdbc:sqlite:" + state);
        try (Connection connection = database.getConnection(); Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
    }
}
