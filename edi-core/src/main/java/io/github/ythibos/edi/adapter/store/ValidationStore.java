package io.github.ythibos.edi.adapter.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.delivery.PipelineIntent;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.CommandEvidence;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.FindingAnswer;
import io.github.ythibos.edi.domain.validation.FindingKey;
import io.github.ythibos.edi.domain.validation.FindingSeverity;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.ShadowValidation;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.validation.ValidationStage;
import io.github.ythibos.edi.domain.validation.VerifyCheck;
import io.github.ythibos.edi.domain.validation.VerifyCommand;

@Component
public class ValidationStore {

    private static final String OF_RECORD = "record";
    private static final String IN_SHADOW = "shadow";
    private static final String SELECT_VALIDATIONS =
            "select id, task_id, head_commit, target_branch, base_commit, intent, publishes, review_round, review_scope, scope_from, scope_merge, outcome,"
                    + " started_at from validation where role = '" + OF_RECORD + "' ";

    private final JdbcClient store;

    public ValidationStore(JdbcClient store) {
        this.store = store;
    }

    public ValidationId nextId() {
        return new ValidationId(store.sql("select coalesce(max(id), 0) + 1 from validation").query((row, _) -> row.getLong(1)).single());
    }

    public void save(Validation validation) {
        saveTheValidation(validation);
        for (int position = 1; position <= validation.stages().size(); position++) {
            saveTheStage(validation.id(), position, validation.stages().get(position - 1));
        }
    }

    public Validation get(ValidationId id) {
        return store.sql(SELECT_VALIDATIONS + "and id = :id")
                .param("id", id.value())
                .query((row, _) -> validationOf(row))
                .optional()
                .orElseThrow(() -> new IllegalArgumentException("No " + id + " is recorded."));
    }

    public Optional<Validation> latestOf(TaskId task) {
        return store.sql(SELECT_VALIDATIONS + "and task_id = :task order by id desc limit 1")
                .param("task", task.value())
                .query((row, _) -> validationOf(row))
                .optional();
    }

    public List<Validation> of(TaskId task) {
        return store.sql(SELECT_VALIDATIONS + "and task_id = :task order by id")
                .param("task", task.value())
                .query((row, _) -> validationOf(row))
                .list();
    }

    public List<ShadowValidation> inShadowOf(TaskId task) {
        return store.sql("select id, task_id, head_commit, outcome from validation where role = :shadow and task_id = :task order by id")
                .param("shadow", IN_SHADOW)
                .param("task", task.value())
                .query((row, _) -> shadowOf(row))
                .list();
    }

    public List<ShadowValidation> leftOpenInShadow() {
        return store.sql("""
                        select id, task_id, head_commit, outcome from validation
                        where role = :shadow
                          and (outcome in (:underWay)
                               or exists (select 1 from validation_reviewer where validation_id = validation.id and ended_at is null))
                        order by id""")
                .param("shadow", IN_SHADOW)
                .param("underWay", ValidationOutcome.wordsUnderWay())
                .query((row, _) -> shadowOf(row))
                .list();
    }

    private static ShadowValidation shadowOf(ResultSet row) throws SQLException {
        return new ShadowValidation(new ValidationId(row.getLong("id")), new TaskId(row.getString("task_id")), row.getString("head_commit"),
                ValidationOutcome.named(row.getString("outcome")));
    }

    public List<ValidationId> verifying() {
        return runningAt(StageName.VERIFY);
    }

    public List<ValidationId> publishing() {
        return runningAt(StageName.PUBLISH);
    }

    public List<ValidationId> readingTheirChecks() {
        return runningAt(StageName.CHECKS);
    }

    public void savePublication(ValidationId id, Publication publication) {
        store.sql("""
                        insert into validation_publication (validation_id, title, description, published_head, release_label)
                        values (:id, :title, :description, :head, :releaseLabel)
                        on conflict (validation_id) do update set title = excluded.title, description = excluded.description,
                            published_head = excluded.published_head, release_label = excluded.release_label""")
                .param("id", id.value())
                .param("title", publication.composed().title())
                .param("description", publication.composed().description())
                .param("head", publication.publishedHead())
                .param("releaseLabel", publication.releaseLabel().orElse(null))
                .update();
    }

    public Optional<Publication> publicationOf(ValidationId id) {
        return store.sql("select title, description, published_head, release_label from validation_publication where validation_id = :id")
                .param("id", id.value())
                .query((row, _) -> publicationOf(row))
                .optional();
    }

    public Optional<Publication> lastPublishedOf(TaskId task) {
        return store.sql("""
                        select publication.title, publication.description, publication.published_head, publication.release_label
                        from validation
                        join validation_publication publication on publication.validation_id = validation.id
                        join validation_stage publish on publish.validation_id = validation.id and publish.name = :publish and publish.state = :passed
                        where validation.task_id = :task and publication.published_head is not null
                        order by validation.id desc limit 1""")
                .param("task", task.value())
                .param("publish", StageName.PUBLISH.word())
                .param("passed", StageState.PASSED.word())
                .query((row, _) -> publicationOf(row))
                .optional();
    }

    public Optional<String> publishedHeadOf(TaskId task) {
        return store.sql("""
                        select publication.published_head from validation
                        join validation_publication publication on publication.validation_id = validation.id
                        join validation_stage publish on publish.validation_id = validation.id and publish.name = :publish and publish.state = :passed
                        where validation.id = (select max(id) from validation where task_id = :task and role = :record)
                          and publication.published_head is not null""")
                .param("task", task.value())
                .param("record", OF_RECORD)
                .param("publish", StageName.PUBLISH.word())
                .param("passed", StageState.PASSED.word())
                .query((row, _) -> row.getString("published_head"))
                .optional();
    }

    private List<ValidationId> runningAt(StageName stage) {
        return store.sql("""
                        select validation.id from validation
                        join validation_stage running on running.validation_id = validation.id and running.name = :stage and running.state = :running
                        where validation.role = :record and validation.outcome = :outcome order by validation.id""")
                .param("record", OF_RECORD)
                .param("stage", stage.word())
                .param("running", StageState.RUNNING.word())
                .param("outcome", ValidationOutcome.RUNNING.words())
                .query((row, _) -> new ValidationId(row.getLong("id")))
                .list();
    }

    private static Publication publicationOf(ResultSet row) throws SQLException {
        return new Publication(new RequestText(row.getString("title"), row.getString("description")), row.getString("published_head"),
                Optional.ofNullable(row.getString("release_label")));
    }

    private void saveTheValidation(Validation validation) {
        store.sql("""
                        insert into validation (id, task_id, head_commit, target_branch, base_commit, intent, role, publishes, review_round,
                                                review_scope, scope_from, scope_merge, outcome, started_at)
                        values (:id, :task, :head, :target, :base, :intent, :role, :publishes, :round, :scope, :scopeFrom, :scopeMerge, :outcome,
                                :started)
                        on conflict (id) do update set outcome = excluded.outcome""")
                .param("id", validation.id().value())
                .param("task", validation.task().value())
                .param("head", validation.head())
                .param("target", validation.target().name())
                .param("base", validation.baseCommit())
                .param("intent", validation.intent().text())
                .param("role", OF_RECORD)
                .param("publishes", validation.publishes())
                .param("round", validation.round())
                .param("scope", validation.scope().kind().words())
                .param("scopeFrom", validation.scope().from())
                .param("scopeMerge", validation.scope().mergingCommit())
                .param("outcome", validation.outcome().words())
                .param("started", Columns.text(validation.started()))
                .update();
    }

    private void saveTheStage(ValidationId id, int position, ValidationStage stage) {
        store.sql("""
                        insert into validation_stage (validation_id, position, name, state, end_to_end)
                        values (:id, :position, :name, :state, :endToEnd)
                        on conflict (validation_id, position) do update set state = excluded.state""")
                .param("id", id.value())
                .param("position", position)
                .param("name", stage.name().word())
                .param("state", stage.state().word())
                .param("endToEnd", stage.endToEnd())
                .update();
        for (int evidence = 1; evidence <= stage.evidence().size(); evidence++) {
            saveTheEvidence(id, stage.name(), evidence, stage.evidence().get(evidence - 1));
        }
        replaceTheFindings(id, stage);
    }

    private void saveTheEvidence(ValidationId id, StageName stage, int position, CommandEvidence evidence) {
        store.sql("""
                        insert into validation_evidence (validation_id, stage, position, check_name, command, log_path, started_at, exit_code,
                                                         duration_ms)
                        values (:id, :stage, :position, :check, :command, :log, :started, :exit, :duration)
                        on conflict (validation_id, stage, position) do update set started_at = excluded.started_at,
                            exit_code = excluded.exit_code, duration_ms = excluded.duration_ms""")
                .param("id", id.value())
                .param("stage", stage.word())
                .param("position", position)
                .param("check", evidence.command().check().word())
                .param("command", evidence.command().commandLine())
                .param("log", evidence.log())
                .param("started", Columns.text(evidence.started()))
                .param("exit", evidence.exit())
                .param("duration", evidence.duration() == null ? null : evidence.duration().toMillis())
                .update();
    }

    private void replaceTheFindings(ValidationId id, ValidationStage stage) {
        store.sql("delete from validation_finding where validation_id = :id and stage = :stage")
                .param("id", id.value())
                .param("stage", stage.name().word())
                .update();
        for (int position = 1; position <= stage.findings().size(); position++) {
            Finding finding = stage.findings().get(position - 1);
            store.sql("""
                            insert into validation_finding (validation_id, stage, position, severity, file, line, description, action, rules_commit,
                                                            raised_again_after, answer, answer_reason)
                            values (:id, :stage, :position, :severity, :file, :line, :description, :action, :rulesCommit, :raisedAgainAfter, :answer,
                                    :answerReason)""")
                    .param("id", id.value())
                    .param("stage", stage.name().word())
                    .param("position", position)
                    .param("severity", finding.severity().word())
                    .param("file", finding.file())
                    .param("line", finding.line())
                    .param("description", finding.description())
                    .param("action", finding.action().word())
                    .param("rulesCommit", finding.rulesCommit())
                    .param("raisedAgainAfter", finding.raisedAgainAfter() == null ? null : finding.raisedAgainAfter().text())
                    .param("answer", finding.answer() == null ? null : finding.answer().kind().word())
                    .param("answerReason", finding.answer() == null ? null : finding.answer().reason())
                    .update();
        }
    }

    private Validation validationOf(ResultSet row) throws SQLException {
        ValidationId id = new ValidationId(row.getLong("id"));
        return new Validation(
                id,
                new TaskId(row.getString("task_id")),
                row.getString("head_commit"),
                new BaseBranch(row.getString("target_branch")),
                row.getString("base_commit"),
                new PipelineIntent(row.getString("intent")),
                row.getBoolean("publishes"),
                row.getInt("review_round"),
                scopeOf(row),
                stagesOf(id),
                ValidationOutcome.named(row.getString("outcome")),
                Columns.instant(row.getString("started_at")));
    }

    private static ReviewScope scopeOf(ResultSet row) throws SQLException {
        return new ReviewScope(ReviewScope.Kind.named(row.getString("review_scope")), row.getString("scope_from"), row.getString("scope_merge"));
    }

    private List<ValidationStage> stagesOf(ValidationId id) {
        return store.sql("select name, state, end_to_end from validation_stage where validation_id = :id order by position")
                .param("id", id.value())
                .query((row, _) -> stageOf(id, row))
                .list();
    }

    private ValidationStage stageOf(ValidationId id, ResultSet row) throws SQLException {
        StageName name = StageName.named(row.getString("name"));
        return new ValidationStage(name, StageState.named(row.getString("state")), evidenceOf(id, name), findingsOf(id, name),
                row.getBoolean("end_to_end"));
    }

    private List<CommandEvidence> evidenceOf(ValidationId id, StageName stage) {
        return store.sql("""
                        select check_name, command, log_path, started_at, exit_code, duration_ms from validation_evidence
                        where validation_id = :id and stage = :stage order by position""")
                .param("id", id.value())
                .param("stage", stage.word())
                .query((row, _) -> new CommandEvidence(
                        new VerifyCommand(VerifyCheck.named(row.getString("check_name")), row.getString("command")),
                        row.getString("log_path"),
                        Columns.instant(row.getString("started_at")),
                        integerOrNone(row, "exit_code"),
                        durationOrNone(row)))
                .list();
    }

    private List<Finding> findingsOf(ValidationId id, StageName stage) {
        return store.sql("""
                        select severity, file, line, description, action, rules_commit, raised_again_after, answer, answer_reason
                        from validation_finding
                        where validation_id = :id and stage = :stage order by position""")
                .param("id", id.value())
                .param("stage", stage.word())
                .query((row, _) -> new Finding(
                        FindingSeverity.named(row.getString("severity")),
                        row.getString("file"),
                        integerOrNone(row, "line"),
                        row.getString("description"),
                        FindingAction.named(row.getString("action")),
                        row.getString("rules_commit"),
                        raisedAgainAfterOf(row),
                        answerOf(row)))
                .list();
    }

    private static FindingKey raisedAgainAfterOf(ResultSet row) throws SQLException {
        String key = row.getString("raised_again_after");
        return key == null ? null : FindingKey.parse(key);
    }

    private static FindingAnswer answerOf(ResultSet row) throws SQLException {
        String answer = row.getString("answer");
        return answer == null ? null : new FindingAnswer(FindingAnswer.Kind.named(answer), row.getString("answer_reason"));
    }

    private static Integer integerOrNone(ResultSet row, String column) throws SQLException {
        int value = row.getInt(column);
        return row.wasNull() ? null : value;
    }

    private static Duration durationOrNone(ResultSet row) throws SQLException {
        long millis = row.getLong("duration_ms");
        return row.wasNull() ? null : Duration.ofMillis(millis);
    }
}
