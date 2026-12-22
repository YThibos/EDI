package io.github.ythibos.edi.web.worker;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.worker.WorkerUserReport;
import io.github.ythibos.edi.domain.worker.WorkerAccount;
import io.github.ythibos.edi.domain.worker.WorkerAccountState;

class WorkerUserReportTextTest {

    private static final WorkerAccount ACCOUNT = new WorkerAccount("edi-worker", "edi-work");

    private final WorkerUserReportText text = new WorkerUserReportText();

    @Test
    void saysThatWorkersLaunchAsTheCoresUserWhenTheProfileNamesNone() {
        assertThat(text.text(WorkerUserReport.unnamed("alice"))).isEqualTo(
                "Workers launch as the same user as the core, alice: the machine profile names no worker user under workers.user.\n");
    }

    @Test
    void reportsACompleteWorkerAccountAndSaysTheLaunchIsUnchanged() {
        assertThat(text.text(WorkerUserReport.named("alice", ACCOUNT, new WorkerAccountState(true, true, true, true, true)))).isEqualTo("""
                Worker user edi-worker: present.
                Worker group edi-work: present, and alice is in it.
                Workers' service edi-workers.service: installed, its tmux server running.
                Workers still launch as the same user as the core, alice.
                """);
    }

    @Test
    void reportsEachMissingPartAndNamesTheInstallThatSetsItUp() {
        assertThat(text.text(WorkerUserReport.named("alice", ACCOUNT, new WorkerAccountState(false, false, false, false, false)))).isEqualTo("""
                Worker user edi-worker: missing.
                Worker group edi-work: missing.
                Workers' service edi-workers.service: not installed.
                ops/install.sh sets up what is missing.
                Workers still launch as the same user as the core, alice.
                """);
    }

    @Test
    void reportsAnOwnerOutsideTheGroupAndAServerThatIsNotRunning() {
        assertThat(text.text(WorkerUserReport.named("alice", ACCOUNT, new WorkerAccountState(true, true, false, true, false)))).isEqualTo("""
                Worker user edi-worker: present.
                Worker group edi-work: present, but alice is not in it.
                Workers' service edi-workers.service: installed, its tmux server not running.
                ops/install.sh sets up what is missing.
                Workers still launch as the same user as the core, alice.
                """);
    }
}
