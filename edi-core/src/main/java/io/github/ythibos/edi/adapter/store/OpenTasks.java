package io.github.ythibos.edi.adapter.store;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

import io.github.ythibos.edi.domain.task.TaskId;

public final class OpenTasks {

    private static final String THE_TASK_TABLE = "select 1 from sqlite_master where type = 'table' and name = 'task'";
    private static final String NOT_CLOSED = "select id from task where closed_at is null order by id";

    private OpenTasks() {
    }

    public static List<TaskId> in(Path store) {
        if (!Files.isRegularFile(store)) {
            return List.of();
        }
        try (Connection database = readOnly(store); Statement statement = database.createStatement()) {
            return holdsTasks(statement) ? notClosed(statement) : List.of();
        } catch (SQLException unreadable) {
            throw new IllegalStateException("The open tasks could not be read from " + store + ".", unreadable);
        }
    }

    private static Connection readOnly(Path store) throws SQLException {
        SQLiteConfig settings = new SQLiteConfig();
        settings.setReadOnly(true);
        SQLiteDataSource database = new SQLiteDataSource(settings);
        database.setUrl("jdbc:sqlite:" + store);
        return database.getConnection();
    }

    private static boolean holdsTasks(Statement statement) throws SQLException {
        try (ResultSet table = statement.executeQuery(THE_TASK_TABLE)) {
            return table.next();
        }
    }

    private static List<TaskId> notClosed(Statement statement) throws SQLException {
        List<TaskId> open = new ArrayList<>();
        try (ResultSet tasks = statement.executeQuery(NOT_CLOSED)) {
            while (tasks.next()) {
                open.add(new TaskId(tasks.getString("id")));
            }
        }
        return open;
    }
}
