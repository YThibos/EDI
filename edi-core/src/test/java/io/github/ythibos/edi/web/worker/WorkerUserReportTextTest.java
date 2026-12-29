package io.github.ythibos.edi.web.worker;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.worker.WorkerUserReport;
import io.github.ythibos.edi.domain.worker.WorkerAccount;
import io.github.ythibos.edi.domain.worker.WorkerAccountState;

class WorkerUserReportTextTest {

    private static final WorkerAccount ACCOUNT = new WorkerAccount("edi-worker");

    private final WorkerUserReportText text = new WorkerUserReportText();

    @Test
    void saysThatWorkersLaunchAsTheCoresUserWhenTheProfileNamesNone() {
        assertThat(text.text(WorkerUserReport.unnamed("alice", "/var/lib/edi-work/copies"))).isEqualTo(
                "Workers launch as the same user as the core, alice: the machine profile names no worker user under workers.user.\n"
                        + "Their isolated copies are in /var/lib/edi-work/copies, owned by alice.\n");
    }

    @Test
    void reportsACompleteWorkerAccountAndSaysTheLaunchIsUnchanged() {
        assertThat(text.text(WorkerUserReport.named("alice", "/var/lib/edi-work/copies", ACCOUNT, new WorkerAccountState(true, true, true, true, true)))).isEqualTo("""
                Worker user edi-worker: present.
                Worker group edi-work: present, and alice is in it.
                Workers' service edi-workers.service: installed, running.
                Workers still launch as the same user as the core, alice.
                Their isolated copies are in /var/lib/edi-work/copies, owned by alice.
                """);
    }

    @Test
    void reportsEachMissingPartAndNamesWhatTheInstallSetsUp() {
        assertThat(text.text(WorkerUserReport.named("alice", "/var/lib/edi-work/copies", ACCOUNT, new WorkerAccountState(false, false, false, false, false)))).isEqualTo("""
                Worker user edi-worker: missing.
                Worker group edi-work: missing.
                Workers' service edi-workers.service: not installed.
                ops/install.sh sets up the user edi-worker, the group edi-work with you in it, the directory /var/lib/edi-work for the isolated copies and, where systemd runs and /usr/bin/tmux is 3.2 or later, the workers' service.
                Workers still launch as the same user as the core, alice.
                Their isolated copies are in /var/lib/edi-work/copies, owned by alice.
                """);
    }

    @Test
    void reportsAnOwnerOutsideTheGroupAndAServiceThatIsNotRunning() {
        assertThat(text.text(WorkerUserReport.named("alice", "/var/lib/edi-work/copies", ACCOUNT, new WorkerAccountState(true, true, false, true, false)))).isEqualTo("""
                Worker user edi-worker: present.
                Worker group edi-work: present, but alice is not in it.
                Workers' service edi-workers.service: installed, not running.
                ops/install.sh sets up the user edi-worker, the group edi-work with you in it, the directory /var/lib/edi-work for the isolated copies and, where systemd runs and /usr/bin/tmux is 3.2 or later, the workers' service.
                Workers still launch as the same user as the core, alice.
                Their isolated copies are in /var/lib/edi-work/copies, owned by alice.
                """);
    }
}
