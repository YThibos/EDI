package io.github.ythibos.edi.domain.visor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.FieldSource;

import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.BranchDeliveryFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.ChangeNotApplied;
import io.github.ythibos.edi.domain.event.DomainEvent.DeferredLaunchFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftMerged;
import io.github.ythibos.edi.domain.event.DomainEvent.StatusReported;
import io.github.ythibos.edi.domain.event.DomainEvent.TaskDone;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerAskedToTrust;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerLaunchFailed;
import io.github.ythibos.edi.domain.event.DomainEvent.WorkerStarted;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.PaneState;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.WorkEvents;

class ExpressionTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final WorkerId WORKER = WorkerId.first(LAMP);

    static final List<DomainEvent> FAILURES_THAT_NEED_THE_CAPTAIN = List.of(
            new WorkerLaunchFailed(LAMP, WORKER, PaneState.values()[0]),
            new WorkerAskedToTrust(LAMP, WORKER, "/copies/fit-lamp"),
            new DeferredLaunchFailed(LAMP, "no slot came free"),
            new BranchDeliveryFailed(LAMP, BranchName.parse("feature/HRN-3"), "the checkout has changes"),
            new ChangeNotApplied(LAMP, "the checkout has changes"));

    @ParameterizedTest
    @CsvSource({ "FAILED, SERIOUS", "BLOCKED, SERIOUS", "WORKING, GLANCE", "NEEDS_DECISION, GLANCE", "PAUSED, GLANCE", "DONE, GLANCE", "RESOLVED, GLANCE" })
    void followsAWorkersNews(StatusState state, Expression expression) {
        StatusReport report = new StatusReport(state, new StatusKey("lamp"), null, "The lamp.");

        assertThat(Expression.causedBy(new StatusReported(LAMP, WORKER, report))).hasValue(expression);
    }

    @ParameterizedTest
    @FieldSource("FAILURES_THAT_NEED_THE_CAPTAIN")
    void turnsSeriousOnAFailureThatNeedsTheCaptain(DomainEvent failure) {
        assertThat(Expression.causedBy(failure)).hasValue(Expression.SERIOUS);
    }

    @Test
    void isPleasedWithAMerge() {
        DraftMerged merged = new DraftMerged(LAMP, WorkEvents.DRAFT, "3333");

        assertThat(Expression.causedBy(merged)).hasValue(Expression.PLEASED);
    }

    @Test
    void followsNothingElse() {
        StatusReport settledByTheCore = StatusReport.resolvedBy(new StatusKey("lamp"), 3);

        assertThat(Expression.causedBy(new TaskDone(LAMP))).isEmpty();
        assertThat(Expression.causedBy(new WorkerStarted(LAMP, WORKER))).isEmpty();
        assertThat(Expression.causedBy(new StatusReported(LAMP, WORKER, settledByTheCore))).isEmpty();
    }

    @ParameterizedTest
    @EnumSource
    void isNamedByOneLowerCaseWord(Expression expression) {
        assertThat(expression.word()).matches("[a-z]+");
        assertThat(Expression.named(expression.word())).isEqualTo(expression);
    }

    @Test
    void refusesAWordThatNamesNone() {
        assertThatIllegalArgumentException().isThrownBy(() -> Expression.named("grin"))
                .withMessage("\"grin\" is no expression; the expressions are reading, serious, smile, smirk, pleased, glance.");
    }

    @Test
    void readsAMessageForTwoSecondsWhateverTheMachineGivesTheOthers() {
        Duration configured = Duration.ofSeconds(7);

        assertThat(Expression.READING.shownFor(configured)).isEqualTo(Duration.ofSeconds(2));
        assertThat(Expression.GLANCE.shownFor(configured)).isEqualTo(configured);
    }
}
