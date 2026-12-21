package io.github.ythibos.edi.adapter.store;

import java.time.Instant;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class PrimaryTaskStore {

    private final JdbcClient store;

    public PrimaryTaskStore(JdbcClient store) {
        this.store = store;
    }

    public void taken(TaskId task, Instant at) {
        store.sql("insert into primary_task (task_id, taken_at) values (:task, :at) on conflict (task_id) do update set taken_at = excluded.taken_at")
                .param("task", task.value())
                .param("at", Columns.text(at))
                .update();
    }

    public void released(TaskId task) {
        store.sql("delete from primary_task where task_id = :task")
                .param("task", task.value())
                .update();
    }

    public boolean holds(TaskId task) {
        return store.sql("select count(*) from primary_task where task_id = :task")
                .param("task", task.value())
                .query((row, _) -> row.getInt(1))
                .single() > 0;
    }
}
