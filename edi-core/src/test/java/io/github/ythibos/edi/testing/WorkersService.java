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
        return confined(command, NOTHING);
    }

    public static boolean confined(String command, Path standardInput) throws IOException, InterruptedException {
        return succeeds(command, standardInput, confinement().stream().map("--property="::concat));
    }

    public static boolean unconfined(String command) throws IOException, InterruptedException {
        return succeeds(command, NOTHING, Stream.empty());
    }

    private static boolean succeeds(String command, Path standardInput, Stream<String> properties) throws IOException, InterruptedException {
        List<String> call = Stream.of(THE_OWNERS_SYSTEMD.stream(), properties, Stream.of("/bin/sh", "-c", command)).flatMap(part -> part).toList();
        Process process = new ProcessBuilder(call).redirectInput(standardInput.toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!process.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("The confined command did not end: " + command);
        }
        return process.exitValue() == 0;
    }
}
