package io.github.ythibos.edi.adapter.machine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.worker.WorkerAccount;
import io.github.ythibos.edi.domain.worker.WorkerAccountState;

@Component
public class OperatingSystemAccounts {

    public static final String WORKERS_SERVICE = "edi-workers.service";
    public static final String WORKERS_RUNTIME_DIRECTORY = "edi-workers";

    private static final int NAME = 0;
    private static final int PASSWD_GID = 3;
    private static final int GROUP_GID = 2;
    private static final int GROUP_MEMBERS = 3;
    private static final int GROUP_FIELDS = 4;
    private static final int PASSWD_FIELDS = 7;

    private final Path etc;
    private final Path run;
    private final String owner;

    public OperatingSystemAccounts(@Value("${edi.machine.etc}") Path etc, @Value("${edi.machine.run}") Path run, @Value("${edi.machine.owner}") String owner) {
        this.etc = etc;
        this.run = run;
        this.owner = owner;
    }

    public String owner() {
        return owner;
    }

    public WorkerAccountState stateOf(WorkerAccount account) {
        Optional<List<String>> group = entryNamed(WorkerAccount.GROUP, "group", GROUP_FIELDS);
        return new WorkerAccountState(entryNamed(account.user(), "passwd", PASSWD_FIELDS).isPresent(), group.isPresent(),
                group.filter(this::holdsTheOwner).isPresent(), Files.exists(etc.resolve("systemd/system").resolve(WORKERS_SERVICE)),
                Files.isDirectory(run.resolve(WORKERS_RUNTIME_DIRECTORY)));
    }

    private boolean holdsTheOwner(List<String> group) {
        return Arrays.asList(group.get(GROUP_MEMBERS).split(",")).contains(owner)
                || entryNamed(owner, "passwd", PASSWD_FIELDS).filter(owners -> owners.get(PASSWD_GID).equals(group.get(GROUP_GID))).isPresent();
    }

    private Optional<List<String>> entryNamed(String name, String database, int fields) {
        try (Stream<String> lines = Files.lines(etc.resolve(database))) {
            return lines.map(line -> List.of(line.split(":", -1))).filter(entry -> entry.size() >= fields && entry.get(NAME).equals(name)).findFirst();
        } catch (IOException | UncheckedIOException unreadable) {
            return Optional.empty();
        }
    }
}
