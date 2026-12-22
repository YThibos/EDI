package io.github.ythibos.edi.application.worker;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.machine.OperatingSystemAccounts;
import io.github.ythibos.edi.domain.worker.WorkerAccount;
import io.github.ythibos.edi.domain.worker.WorkerAccountState;

@Tag("application")
class WorkerUserQueryTest {

    @TempDir
    private Path directory;

    @Test
    void reportsTheOwnersLaunchWhenTheProfileNamesNoWorkerUser() throws IOException {
        assertThat(query("tracker:\n  kind: none\n").current()).isEqualTo(WorkerUserReport.unnamed("alice"));
    }

    @Test
    void reportsTheStateOfTheAccountTheProfileNames() throws IOException {
        Files.createDirectories(directory.resolve("etc"));
        Files.writeString(directory.resolve("etc/passwd"), "edi-worker:x:998:997::/home/edi-worker:/bin/bash\n");
        Files.writeString(directory.resolve("etc/group"), "edi-work:x:997:alice\n");

        assertThat(query("workers:\n  user: edi-worker\n").current()).isEqualTo(WorkerUserReport.named("alice", new WorkerAccount("edi-worker", "edi-work"),
                new WorkerAccountState(true, true, true, false, false)));
    }

    private WorkerUserQuery query(String profile) throws IOException {
        Path home = Files.createDirectories(directory.resolve("home/config"));
        Files.writeString(home.resolve("machine.yaml"), profile);
        return new WorkerUserQuery(new MachineProfile(new EdiHome(directory.resolve("home"))),
                new OperatingSystemAccounts(directory.resolve("etc"), directory.resolve("run"), "alice"));
    }
}
