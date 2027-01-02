package io.github.ythibos.edi.web.worker;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.worker.WorkerDetail;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.inbox.InboxMessage;
import io.github.ythibos.edi.domain.status.StatusKey;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.BootId;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.domain.worker.WorkerLaunch;
import io.github.ythibos.edi.domain.worker.WorkerWindow;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.testing.ValidationFixtures;

class WorkerDetailTextTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final Instant AT = PresenterFixtures.AT;
    private static final StatusKey COLOUR = new StatusKey("lamp-colour");

    private final WorkerDetailText text = new WorkerDetailText(PresenterFixtures.healthWords(), PresenterFixtures.moments());

    @Test
    void showsAWorkingWorkersWholeLastStatusAndItsValidation() {
        Worker working = launched().promptSubmitted(AT.plusSeconds(60))
                .reported(new StatusReport(StatusState.WORKING, null, null, "Fitting the lamp.\nThe bracket comes next."), AT.plusSeconds(120));

        assertThat(text.text(new WorkerDetail(working, List.of(), ValidationFixtures.reviewing(LAMP, 7, "abc1234")))).isEqualTo("""
                fit-lamp#1, implementation, on claude-opus-5-5 at high
                State: busy since 2026-10-15 09:31 UTC.
                Last status, 2026-10-15 09:32 UTC: working
                  the worker's words: "Fitting the lamp.
                  The bracket comes next."
                Steers (0)
                Validation 7 is still at work in its Verify and Review stages.
                """);
    }

    @Test
    void showsAnOpenQuestionInFullWithItsKeyAndTheSteersWithTheirAcknowledgement() {
        Worker asking = launched().promptSubmitted(AT.plusSeconds(60))
                .reported(new StatusReport(StatusState.NEEDS_DECISION, COLOUR, null, "Brass or copper?\nThe brass one is heavier."), AT.plusSeconds(120));
        InboxMessage acknowledged = new InboxMessage(LAMP, 1, "Use the brass bracket.", null, AT.plusSeconds(180), AT.plusSeconds(200),
                AT.plusSeconds(240), null);
        InboxMessage waiting = InboxMessage.sent(LAMP, 2, "Copper, polished.\nKeep the old screws.", COLOUR, AT.plusSeconds(300));

        assertThat(text.text(new WorkerDetail(asking, List.of(acknowledged, waiting), null))).isEqualTo("""
                fit-lamp#1, implementation, on claude-opus-5-5 at high
                State: busy since 2026-10-15 09:31 UTC.
                Last status, 2026-10-15 09:32 UTC: needs-decision (lamp-colour)
                  the worker's words: "Brass or copper?
                  The brass one is heavier."
                Open question lamp-colour: it waits on the primary since 2026-10-15 09:32 UTC; edi steer fit-lamp --resolves lamp-colour answers it.
                Steers (2)
                  1  sent 2026-10-15 09:33 UTC, acknowledged 2026-10-15 09:34 UTC
                     Use the brass bracket.
                  2  sent 2026-10-15 09:35 UTC, not yet received, resolving lamp-colour
                     Copper, polished.
                     Keep the old screws.
                No validation has run yet.
                """);
    }

    @Test
    void showsTheSettlementOfAQuestionAsEdisOwnWordsWithoutTheWorkersLabel() {
        Worker settled = launched().promptSubmitted(AT.plusSeconds(60))
                .reported(new StatusReport(StatusState.NEEDS_DECISION, COLOUR, null, "Brass or copper?"), AT.plusSeconds(120))
                .settledBy(InboxMessage.sent(LAMP, 2, "Copper, polished.", COLOUR, AT.plusSeconds(180)), AT.plusSeconds(180));

        assertThat(text.text(new WorkerDetail(settled, List.of(), null))).contains("""
                Last status, 2026-10-15 09:33 UTC: resolved (lamp-colour)
                  resolved by message 2
                Steers (0)
                """).doesNotContain("the worker's words");
    }

    @Test
    void showsAFailedLaunchOnlyUntilTheWorkerSendsItsFirstHook() {
        Worker failed = launched().launchFailed(AT.plusSeconds(30));
        Worker startedAfterAll = failed.promptSubmitted(AT.plusSeconds(60));

        assertThat(text.text(new WorkerDetail(failed, List.of(), null))).contains("State: launch failed at 2026-10-15 09:30 UTC.\n");
        assertThat(text.text(new WorkerDetail(startedAfterAll, List.of(), null))).contains("State: busy since 2026-10-15 09:31 UTC.\n");
    }

    @Test
    void showsAFinishedWorkersDoneAndItsCheck() {
        Worker finished = launched().promptSubmitted(AT.plusSeconds(60))
                .reported(new StatusReport(StatusState.DONE, null, null, "The lamp is fitted."), AT.plusSeconds(120))
                .turnEnded(AT.plusSeconds(150));

        assertThat(text.text(new WorkerDetail(finished, List.of(), ValidationFixtures.passed(LAMP, 8, "abc1234")))).isEqualTo("""
                fit-lamp#1, implementation, on claude-opus-5-5 at high
                State: idle since 2026-10-15 09:32 UTC.
                Done check: accepted.
                Last status, 2026-10-15 09:32 UTC: done
                  the worker's words: "The lamp is fitted."
                Steers (0)
                Validation 8 passed at abc1234.
                """);
    }

    @Test
    void showsAWorkerWhoseTurnEndedOnAnErrorAsStoppedOnItWithTheActThatPutsItRight() {
        Worker stopped = launched().promptSubmitted(AT.plusSeconds(60)).stoppedOnAnError(new ErrorStop(AT.plusSeconds(120), "overloaded"));

        assertThat(text.text(new WorkerDetail(stopped, List.of(), null))).isEqualTo("""
                fit-lamp#1, implementation, on claude-opus-5-5 at high
                State: stopped on an error since 2026-10-15 09:32 UTC (overloaded).
                Last status: none yet.
                Steers (0)
                No validation has run yet.
                """);
    }

    @Test
    void showsAWorkerStoppedOnAnErrorThatReportedSinceByItsActivityAgain() {
        Worker reporting = launched().promptSubmitted(AT.plusSeconds(60)).stoppedOnAnError(new ErrorStop(AT.plusSeconds(120), "overloaded"))
                .reported(new StatusReport(StatusState.WORKING, null, null, "Back at the lamp."), AT.plusSeconds(180));

        assertThat(text.text(new WorkerDetail(reporting, List.of(), null))).contains("State: idle since 2026-10-15 09:32 UTC.").doesNotContain("error");
    }

    private static Worker launched() {
        return Worker.launched(WorkerId.first(LAMP), UUID.randomUUID(), CategoryId.IMPLEMENTATION,
                new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH), new WorkerWindow("edi", 1L, AT, "@1", 2L),
                new WorkerLaunch(LaunchKind.DISPATCH, AT, new BootId("boot"), LoginName.DEFAULT));
    }
}
