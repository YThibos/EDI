package io.github.ythibos.edi.adapter.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.Slice;
import io.github.ythibos.edi.domain.plan.SliceWait;
import io.github.ythibos.edi.domain.plan.UnknownPlan;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.AwaitedStage;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;

@Component
public class PlanStore {

    private final JdbcClient store;

    public PlanStore(JdbcClient store) {
        this.store = store;
    }

    public boolean contains(WorkKey key) {
        return store.sql("select count(*) from plan where work_key = :key")
                .param("key", key.toString())
                .query((row, _) -> row.getInt(1))
                .single() > 0;
    }

    public void insert(Plan plan, Instant addedAt) {
        insertHeading(plan.heading(), addedAt);
        plan.slices().forEach(slice -> insertSlice(plan.key(), slice));
    }

    public Plan get(WorkKey key) {
        PlanHeading heading = store.sql("select work_key, title, project, report, go, go_session, go_message, capacity, effort from plan where work_key = :key")
                .param("key", key.toString())
                .query((row, _) -> heading(row))
                .optional()
                .orElseThrow(() -> new UnknownPlan(key));
        return new Plan(heading, slicesOf(key));
    }

    public Optional<PlanHeading> headingOfTheSlice(TaskId task) {
        return store.sql("""
                        select plan.work_key, title, project, report, go, go_session, go_message, capacity, effort
                        from plan join plan_slice on plan_slice.plan_key = plan.work_key
                        where plan_slice.task_id = :task""")
                .param("task", task.value())
                .query((row, _) -> heading(row))
                .optional();
    }

    public List<WorkKey> underway() {
        return store.sql("""
                        select work_key from plan
                        where exists (select 1 from plan_slice join task on task.id = plan_slice.task_id
                                      where plan_slice.plan_key = plan.work_key and task.stage not in (:notStarted))
                          and exists (select 1 from plan_slice join task on task.id = plan_slice.task_id
                                      where plan_slice.plan_key = plan.work_key and task.stage not in (:finished))
                        order by added_at, work_key""")
                .param("notStarted", stageWords(TaskStage.QUEUED, TaskStage.DROPPED))
                .param("finished", stageWords(TaskStage.LANDED, TaskStage.RETIRED, TaskStage.DROPPED))
                .query((row, _) -> WorkKey.parse(row.getString("work_key")))
                .list();
    }

    public List<WorkKey> withQueuedSlices() {
        return store.sql("""
                        select work_key from plan
                        where exists (select 1 from plan_slice join task on task.id = plan_slice.task_id
                                      where plan_slice.plan_key = plan.work_key and task.stage = :queued)
                        order by added_at, work_key""")
                .param("queued", TaskStage.QUEUED.word())
                .query((row, _) -> WorkKey.parse(row.getString("work_key")))
                .list();
    }

    private void insertHeading(PlanHeading heading, Instant addedAt) {
        store.sql("insert into plan (work_key, title, project, report, go, go_session, go_message, capacity, effort, added_at)"
                        + " values (:key, :title, :project, :report, :go, :goSession, :goMessage, :capacity, :effort, :addedAt)")
                .param("key", heading.key().toString())
                .param("title", heading.title())
                .param("project", heading.project().value())
                .param("report", heading.report())
                .param("go", heading.go().words())
                .param("goSession", heading.go() instanceof PlanGo.CitedMessage typed ? typed.session().toString() : null)
                .param("goMessage", heading.go() instanceof PlanGo.CitedMessage typed ? typed.message() : null)
                .param("capacity", heading.capacity())
                .param("effort", heading.effort() == null ? null : heading.effort().word())
                .param("addedAt", Columns.text(addedAt))
                .update();
    }

    private void insertSlice(WorkKey plan, Slice slice) {
        SliceWait.After after = slice.awaits() instanceof SliceWait.After waitsAfter ? waitsAfter : null;
        store.sql("insert into plan_slice (plan_key, number, task_id, category, waits_after, waits_until)"
                        + " values (:plan, :number, :task, :category, :after, :until)")
                .param("plan", plan.toString())
                .param("number", slice.number())
                .param("task", slice.task().value())
                .param("category", slice.category().value())
                .param("after", after == null ? null : after.slice())
                .param("until", after == null ? null : after.stage().word())
                .update();
    }

    private List<Slice> slicesOf(WorkKey plan) {
        return store.sql("select number, task_id, category, waits_after, waits_until from plan_slice where plan_key = :plan order by number")
                .param("plan", plan.toString())
                .query((row, _) -> slice(row))
                .list();
    }

    private static PlanHeading heading(ResultSet row) throws SQLException {
        String effort = row.getString("effort");
        return new PlanHeading(WorkKey.parse(row.getString("work_key")), row.getString("title"), new ProjectName(row.getString("project")),
                row.getString("report"), goOf(row), row.getInt("capacity"), effort == null ? null : EffortLevel.named(effort));
    }

    private static PlanGo goOf(ResultSet row) throws SQLException {
        String session = row.getString("go_session");
        return session == null
                ? PlanGo.named(row.getString("go"))
                : new PlanGo.CitedMessage(UUID.fromString(session), row.getInt("go_message"), row.getString("go"));
    }

    private static Slice slice(ResultSet row) throws SQLException {
        return new Slice(row.getInt("number"), new TaskId(row.getString("task_id")), new CategoryId(row.getString("category")), waitOf(row));
    }

    private static SliceWait waitOf(ResultSet row) throws SQLException {
        String until = row.getString("waits_until");
        return until == null ? new SliceWait.None() : new SliceWait.After(row.getInt("waits_after"), AwaitedStage.named(until));
    }

    private static List<String> stageWords(TaskStage... stages) {
        return Arrays.stream(stages).map(TaskStage::word).toList();
    }
}
