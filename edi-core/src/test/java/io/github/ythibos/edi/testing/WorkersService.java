package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

public final class WorkersService {

    private static final Path UNIT = RepositoryRoot.path().resolve("ops/edi-workers.service");
    private static final Set<String> CONFINING_SETTINGS = Set.of("InaccessiblePaths", "TemporaryFileSystem", "BindPaths", "BindReadOnlyPaths",
            "ProtectHome", "PrivateTmp", "NoNewPrivileges");
    private static final List<String> THE_OWNERS_SYSTEMD = List.of("systemd-run", "--user", "--quiet", "--collect", "--wait", "--pipe");
    private static final Path NOTHING = Path.of("/dev/null");

    private WorkersService() {
    }

    public static List<String> confinement() throws IOException {
        try (Stream<String> lines = Files.lines(UNIT)) {
            return lines.filter(line -> CONFINING_SETTINGS.contains(line.split("=", 2)[0])).toList();
        }
    }

    public static boolean canBeTriedHere() {
        return InstalledPrograms.answers("systemd-run", "--user", "--quiet", "--collect", "--wait", "true");
    }

    public static boolean confined(String command) throws IOException, InterruptedException {
        return succeeds(command, confinement());
    }

    public static boolean confinedWithout(String setting, String command) throws IOException, InterruptedException {
        return succeeds(command, confinement().stream().filter(line -> !line.startsWith(setting + "=")).toList());
    }

    public static boolean unconfined(String command) throws IOException, InterruptedException {
        return succeeds(command, List.of());
    }

    private static boolean succeeds(String command, List<String> settings) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(underTheOwnersSystemd(command, settings)).redirectInput(NOTHING.toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!process.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("The command did not end: " + command);
        }
        return process.exitValue() == 0;
    }

    private static List<String> underTheOwnersSystemd(String command, List<String> settings) {
        return Stream.of(THE_OWNERS_SYSTEMD.stream(), settings.stream().map("--property="::concat), Stream.of("/bin/sh", "-c", command))
                .flatMap(part -> part).toList();
    }
}
