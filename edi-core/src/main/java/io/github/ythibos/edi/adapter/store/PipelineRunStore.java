package io.github.ythibos.edi.adapter.store;

import java.time.Instant;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.PipelineRun;

@Component
public class PipelineRunStore {

    private final JdbcClient store;

    public PipelineRunStore(JdbcClient store) {
        this.store = store;
    }

    public Optional<PipelineRun> latestOf(TaskId task) {
        return store.sql("""
                        select run_id, status, step, stopped_by_the_pipeline_service, head_commit, merge_request, checks_passed
                        from pipeline_run where task_id = :task order by seen_at desc, run_id desc limit 1""")
                .param("task", task.value())
                .query((row, _) -> new PipelineRun(row.getString("run_id"), row.getString("status"), row.getString("step"),
                        row.getBoolean("stopped_by_the_pipeline_service"), row.getString("head_commit"), row.getString("merge_request"),
                        row.getBoolean("checks_passed")))
                .optional();
    }

    public void save(TaskId task, PipelineRun run, Instant at) {
        store.sql("""
                        insert into pipeline_run (run_id, task_id, status, step, stopped_by_the_pipeline_service, head_commit, merge_request,
                                                  checks_passed, seen_at, observed_at)
                        values (:run, :task, :status, :step, :stopped, :head, :mergeRequest, :checksPassed, :at, :at)
                        on conflict (run_id) do update set status = excluded.status, step = excluded.step,
                            stopped_by_the_pipeline_service = excluded.stopped_by_the_pipeline_service,
                            head_commit = excluded.head_commit, merge_request = excluded.merge_request, checks_passed = excluded.checks_passed,
                            observed_at = excluded.observed_at""")
                .param("run", run.id())
                .param("task", task.value())
                .param("status", run.status())
                .param("step", run.step())
                .param("stopped", run.stoppedByThePipelineService() ? 1 : 0)
                .param("head", run.headCommit())
                .param("mergeRequest", run.mergeRequestUrl())
                .param("checksPassed", run.checksPassed() ? 1 : 0)
                .param("at", Columns.text(at))
                .update();
    }
}
