package io.github.ythibos.edi.adapter.pipeline;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import io.github.ythibos.edi.application.port.Pipeline.ValidatedBranch;

final class PipelineRuns {

    private static final String LATEST_RUN_OF_A_BRANCH = """
            select run.id
            from runs run
            join repos repository on repository.id = run.repo_id
            where repository.working_path in (?, ?) and run.branch = ?
            order by run.created_at desc, run.id desc
            limit 1""";

    private PipelineRuns() {
    }

    static Optional<String> latestRecordedIn(Path stateDatabase, ValidatedBranch branch) {
        if (!Files.isRegularFile(stateDatabase)) {
            return Optional.empty();
        }
        try (Connection database = PipelineState.readOnly(stateDatabase);
                PreparedStatement query = database.prepareStatement(LATEST_RUN_OF_A_BRANCH)) {
            PipelineState.bindTheBranch(query, branch);
            return firstRunOf(query);
        } catch (SQLException unreadable) {
            return Optional.empty();
        }
    }

    private static Optional<String> firstRunOf(PreparedStatement query) throws SQLException {
        try (ResultSet runs = query.executeQuery()) {
            return runs.next() ? Optional.of(runs.getString("id")) : Optional.empty();
        }
    }
}
