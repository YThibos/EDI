package io.github.ythibos.edi.adapter.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.validation.CutOff;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.LimitPark;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.UsageLimit;
import io.github.ythibos.edi.domain.worker.WorkerWindow;

@Component
public class ReviewerStore {

    private static final String REVIEWER_COLUMNS = """
            select validation_id, kind, round, attempt, session_id, login, tmux_socket, server_pid, server_started_at, window_id, pane_pid, launched_at,
                   boot_id,
                   rules_commit, transcript, limit_name, limit_resets_at, limit_parked_at, resumed_at, input_tokens, cache_read_tokens, cache_write_tokens,
                   output_tokens, refused_stops, reported_at, ended_at, cut_off_cause, cut_off_reason
            from validation_reviewer\s""";
    private static final String SELECT_REVIEWERS = REVIEWER_COLUMNS
            + "where exists (select 1 from validation where validation.id = validation_reviewer.validation_id and validation.role = 'record') ";

    private final JdbcClient store;

    public ReviewerStore(JdbcClient store) {
        this.store = store;
    }

    public void insert(Reviewer reviewer, String tokenDigest) {
        store.sql("""
                        insert into validation_reviewer (validation_id, kind, round, attempt, session_id, login, tmux_socket, server_pid, server_started_at,
                                                         window_id, pane_pid, launched_at, boot_id, token_hash, rules_commit, input_tokens,
                                                         cache_read_tokens, cache_write_tokens, output_tokens, refused_stops)
                        values (:validation, :kind, :round, :attempt, :session, :login, :socket, :serverPid, :serverStartedAt, :window, :panePid, :launchedAt,
                                :boot, :token, :rulesCommit, 0, 0, 0, 0, 0)""")
                .param("validation", reviewer.validation().value())
                .param("kind", reviewer.kind().word())
                .param("round", reviewer.round())
                .param("attempt", reviewer.attempt())
                .param("session", reviewer.session().toString())
                .param("login", reviewer.login().value())
                .param("socket", reviewer.window().socket())
                .param("serverPid", reviewer.window().serverPid())
                .param("serverStartedAt", Columns.text(reviewer.window().serverStartedAt()))
                .param("window", reviewer.window().windowId())
                .param("panePid", reviewer.window().panePid())
                .param("launchedAt", Columns.text(reviewer.launchedAt()))
                .param("boot", reviewer.boot() == null ? null : reviewer.boot().value())
                .param("token", tokenDigest)
                .param("rulesCommit", reviewer.rulesCommit())
                .update();
    }

    public void update(Reviewer reviewer) {
        LimitPark park = reviewer.limitPark();
        CutOff cutOff = reviewer.cutOff();
        store.sql("""
                        update validation_reviewer set transcript = :transcript, limit_name = :limit, limit_resets_at = :resetsAt,
                            limit_parked_at = :parkedAt, resumed_at = :resumedAt, input_tokens = :input, cache_read_tokens = :cacheRead,
                            cache_write_tokens = :cacheWrite, output_tokens = :output, refused_stops = :refusedStops,
                            reported_at = :reportedAt, ended_at = :endedAt, cut_off_cause = :cutOffCause, cut_off_reason = :cutOffReason
                        where validation_id = :validation and kind = :kind and round = :round and attempt = :attempt and ended_at is null""")
                .param("transcript", reviewer.transcript())
                .param("limit", park == null ? null : park.limit().name())
                .param("resetsAt", park == null ? null : Columns.text(park.limit().resetsAt()))
                .param("parkedAt", park == null ? null : Columns.text(park.parkedAt()))
                .param("resumedAt", Columns.text(reviewer.resumedAt()))
                .param("input", reviewer.tokens().input())
                .param("cacheRead", reviewer.tokens().cacheRead())
                .param("cacheWrite", reviewer.tokens().cacheWrite())
                .param("output", reviewer.tokens().output())
                .param("refusedStops", reviewer.refusedStops())
                .param("reportedAt", Columns.text(reviewer.reportedAt()))
                .param("endedAt", Columns.text(reviewer.endedAt()))
                .param("cutOffCause", cutOff == null ? null : cutOff.cause().word())
                .param("cutOffReason", cutOff == null ? null : cutOff.reason())
                .param("validation", reviewer.validation().value())
                .param("kind", reviewer.kind().word())
                .param("round", reviewer.round())
                .param("attempt", reviewer.attempt())
                .update();
    }

    public Optional<Reviewer> latestOf(ValidationId validation, ReviewerKind kind) {
        return store.sql(SELECT_REVIEWERS + "and validation_id = :validation and kind = :kind order by round desc, attempt desc limit 1")
                .param("validation", validation.value())
                .param("kind", kind.word())
                .query((row, _) -> reviewerOf(row))
                .optional();
    }

    public List<Reviewer> everyAttemptOf(ValidationId validation, ReviewerKind kind) {
        return store.sql(SELECT_REVIEWERS + "and validation_id = :validation and kind = :kind order by round, attempt")
                .param("validation", validation.value())
                .param("kind", kind.word())
                .query((row, _) -> reviewerOf(row))
                .list();
    }

    public Optional<Reviewer> reviewingOf(ValidationId validation) {
        return store.sql(SELECT_REVIEWERS + "and validation_id = :validation and ended_at is null")
                .param("validation", validation.value())
                .query((row, _) -> reviewerOf(row))
                .optional();
    }

    public List<Reviewer> reviewing() {
        return store.sql(SELECT_REVIEWERS + "and ended_at is null order by validation_id")
                .query((row, _) -> reviewerOf(row))
                .list();
    }

    public Optional<Reviewer> reviewingInShadowOf(ValidationId validation) {
        return store.sql(REVIEWER_COLUMNS + """
                        where validation_id = :validation and ended_at is null
                          and exists (select 1 from validation where validation.id = validation_reviewer.validation_id and validation.role = 'shadow')""")
                .param("validation", validation.value())
                .query((row, _) -> reviewerOf(row))
                .optional();
    }

    public Optional<Reviewer> reviewingWithToken(String tokenDigest) {
        return store.sql(SELECT_REVIEWERS + "and token_hash = :token and ended_at is null")
                .param("token", tokenDigest)
                .query((row, _) -> reviewerOf(row))
                .optional();
    }

    public List<ValidationId> awaitingTheirReviewer() {
        return store.sql("""
                        select validation.id from validation
                        join validation_stage review on review.validation_id = validation.id and review.name = :review and review.state = :running
                        where validation.role = 'record' and validation.outcome = :outcome
                          and not exists (select 1 from validation_reviewer reviewer
                                          where reviewer.validation_id = validation.id and reviewer.kind = :kind
                                            and reviewer.cut_off_cause is null)
                        order by validation.id""")
                .param("review", StageName.REVIEW.word())
                .param("kind", ReviewerKind.READER.word())
                .param("running", StageState.RUNNING.word())
                .param("outcome", ValidationOutcome.RUNNING.words())
                .query((row, _) -> new ValidationId(row.getLong("id")))
                .list();
    }

    private static Reviewer reviewerOf(ResultSet row) throws SQLException {
        String boot = row.getString("boot_id");
        return new Reviewer(
                new ValidationId(row.getLong("validation_id")),
                ReviewerKind.named(row.getString("kind")),
                row.getInt("round"),
                row.getInt("attempt"),
                UUID.fromString(row.getString("session_id")),
                new LoginName(row.getString("login")),
                new WorkerWindow(
                        row.getString("tmux_socket"),
                        row.getLong("server_pid"),
                        Columns.instant(row.getString("server_started_at")),
                        row.getString("window_id"),
                        row.getLong("pane_pid")),
                Columns.instant(row.getString("launched_at")),
                boot == null ? null : new BootId(boot),
                row.getString("rules_commit"),
                row.getString("transcript"),
                limitPark(row),
                Columns.instant(row.getString("resumed_at")),
                new TokenUsage(row.getLong("input_tokens"), row.getLong("cache_read_tokens"), row.getLong("cache_write_tokens"),
                        row.getLong("output_tokens")),
                row.getInt("refused_stops"),
                Columns.instant(row.getString("reported_at")),
                Columns.instant(row.getString("ended_at")),
                cutOff(row));
    }

    private static CutOff cutOff(ResultSet row) throws SQLException {
        String cause = row.getString("cut_off_cause");
        return cause == null ? null : new CutOff(CutOff.Cause.named(cause), row.getString("cut_off_reason"));
    }

    private static LimitPark limitPark(ResultSet row) throws SQLException {
        String name = row.getString("limit_name");
        if (name == null) {
            return null;
        }
        return new LimitPark(new UsageLimit(name, Columns.instant(row.getString("limit_resets_at"))), Columns.instant(row.getString("limit_parked_at")));
    }
}
