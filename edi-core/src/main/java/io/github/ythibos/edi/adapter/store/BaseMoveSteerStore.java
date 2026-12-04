package io.github.ythibos.edi.adapter.store;

import java.time.Instant;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class BaseMoveSteerStore {

    private final JdbcClient store;

    public BaseMoveSteerStore(JdbcClient store) {
        this.store = store;
    }

    public boolean steered(TaskId task, BaseBranch target, String targetCommit) {
        return store.sql("select count(*) from base_move_steer where task_id = :task and target_branch = :target and target_commit = :commit")
                .param("task", task.value())
                .param("target", target.name())
                .param("commit", targetCommit)
                .query(Integer.class)
                .single() > 0;
    }

    public void record(TaskId task, BaseBranch target, String targetCommit, Instant at) {
        store.sql("""
                        insert into base_move_steer (task_id, target_branch, target_commit, steered_at) values (:task, :target, :commit, :at)
                        on conflict (task_id, target_branch, target_commit) do nothing""")
                .param("task", task.value())
                .param("target", target.name())
                .param("commit", targetCommit)
                .param("at", Columns.text(at))
                .update();
    }
}
