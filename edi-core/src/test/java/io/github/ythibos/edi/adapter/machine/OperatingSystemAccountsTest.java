package io.github.ythibos.edi.adapter.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.worker.WorkerAccount;
import io.github.ythibos.edi.domain.worker.WorkerAccountState;

class OperatingSystemAccountsTest {

    private static final WorkerAccount ACCOUNT = new WorkerAccount("edi-worker", "edi-work");
    private static final String PASSWD = "root:x:0:0:root:/root:/bin/bash\nalice:x:1000:1000:Alice:/home/alice:/bin/bash\nedi-worker:x:998:997::/home/edi-worker:/bin/bash\n";

    @TempDir
    private Path machine;

    @Test
    void findsNothingOnAMachineWithoutTheWorkerAccount() throws IOException {
        writeAccounts(PASSWD.replace("edi-worker:x:998:997::/home/edi-worker:/bin/bash\n", ""), "alice:x:1000:\n");

        assertThat(accounts().stateOf(ACCOUNT)).isEqualTo(new WorkerAccountState(false, false, false, false, false));
    }

    @Test
    void findsTheUserAndTheGroupAndTheOwnerAmongTheGroupsMembers() throws IOException {
        writeAccounts(PASSWD, "edi-work:x:997:edi-worker,alice\n");

        assertThat(accounts().stateOf(ACCOUNT)).isEqualTo(new WorkerAccountState(true, true, true, false, false));
    }

    @Test
    void findsTheOwnerWhoseOwnPrimaryGroupIsTheWorkerGroup() throws IOException {
        writeAccounts(PASSWD.replace("alice:x:1000:1000", "alice:x:1000:997"), "edi-work:x:997:\n");

        assertThat(accounts().stateOf(ACCOUNT).ownerInGroup()).isTrue();
    }

    @Test
    void doesNotCountAnOwnerWhoseNameOnlyStartsLikeAMember() throws IOException {
        writeAccounts(PASSWD, "edi-work:x:997:alicia,edi-worker\n");

        assertThat(accounts().stateOf(ACCOUNT)).isEqualTo(new WorkerAccountState(true, true, false, false, false));
    }

    @Test
    void findsTheInstalledUnitAndItsRunningServer() throws IOException {
        writeAccounts(PASSWD, "edi-work:x:997:alice\n");
        Files.createDirectories(machine.resolve("etc/systemd/system"));
        Files.writeString(machine.resolve("etc/systemd/system/edi-workers.service"), "[Unit]\n");
        assertThat(accounts().stateOf(ACCOUNT)).isEqualTo(new WorkerAccountState(true, true, true, true, false));

        Files.createDirectories(machine.resolve("run/edi-workers"));
        Files.writeString(machine.resolve("run/edi-workers/tmux.sock"), "");

        assertThat(accounts().stateOf(ACCOUNT)).isEqualTo(new WorkerAccountState(true, true, true, true, true));
        assertThat(accounts().stateOf(ACCOUNT).isComplete()).isTrue();
    }

    @Test
    void ignoresAMachineWhoseAccountFilesCannotBeRead() {
        assertThat(accounts().stateOf(ACCOUNT)).isEqualTo(new WorkerAccountState(false, false, false, false, false));
    }

    private OperatingSystemAccounts accounts() {
        return new OperatingSystemAccounts(machine.resolve("etc"), machine.resolve("run"), "alice");
    }

    private void writeAccounts(String passwd, String groups) throws IOException {
        Files.createDirectories(machine.resolve("etc"));
        Files.writeString(machine.resolve("etc/passwd"), passwd);
        Files.writeString(machine.resolve("etc/group"), groups);
    }
}
