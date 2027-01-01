package io.github.ythibos.edi.testing.shell;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import io.github.ythibos.edi.testing.Patience;

public final class ThrowawayPlace {

    public static final String LOOKED_UP_PROCESS = ThrowawayPrograms.LOOKED_UP_PROCESS;
    public static final String WAKE = ThrowawayPrograms.WAKE;

    private static final String COPY_IN_AN_EXAMPLE = "/throwaway/copy";
    private static final String EDI_HOME_IN_AN_EXAMPLE = "/throwaway/home";
    private static final File NO_INPUT = new File("/dev/null");

    private final Path root;
    private final Path copy;
    private final Path ediHome;
    private final Path userHome;
    private final ThrowawayPrograms programs;
    private final WatchedFiles files = new WatchedFiles();
    private final Map<String, String> environment = new HashMap<>();

    private ThrowawayPlace(Path root, Path copy, Path ediHome, ThrowawayPrograms programs) {
        this.root = root;
        this.copy = copy;
        this.ediHome = ediHome;
        this.userHome = root.resolve("user");
        this.programs = programs;
        files.watch(copy);
        environment.putAll(ownEnvironment());
    }

    public static ThrowawayPlace in(Path root, Path copy, Path ediHome) throws IOException {
        ThrowawayPlace place = new ThrowawayPlace(root, copy, ediHome, ThrowawayPrograms.in(root));
        place.keepTheShellsOwnKillOut();
        place.keepCurlOffTheNetwork();
        return place;
    }

    public ThrowawayPlace withTheReal(String program) throws IOException {
        programs.replaceByTheReal(program);
        return this;
    }

    public ThrowawayPlace with(Map<String, String> variables) {
        environment.putAll(variables);
        return this;
    }

    public ThrowawayPlace watching(Path directory) {
        files.watch(directory);
        return this;
    }

    public ThrowawayPlace laidOutBy(Laying laying) {
        files.areLaidOutBy(laying);
        return this;
    }

    boolean offers(String program) {
        return programs.offer(program);
    }

    String located(String command) {
        return command.replace(COPY_IN_AN_EXAMPLE, copy.toString()).replace(EDI_HOME_IN_AN_EXAMPLE, ediHome.toString());
    }

    WhatTheShellDid run(RealShell shell, String command) throws IOException {
        files.putBackOnceChanged();
        String output = outputOf(shell, command) + takeWhatCurlPosted();
        return new WhatTheShellDid(programs.takeTheCalls(), files.changes(), output);
    }

    void clearAway() {
        programs.clearAway();
    }

    private Map<String, String> ownEnvironment() {
        return Map.ofEntries(
                Map.entry("PATH", programs.directory().toString()),
                Map.entry("HOME", userHome.toString()),
                Map.entry("ZDOTDIR", userHome.toString()),
                Map.entry("BASH_ENV", bashStart().toString()),
                Map.entry("EDI_HOME", ediHome.toString()),
                Map.entry("TMPDIR", root.toString()),
                Map.entry("TMUX_TMPDIR", root.toString()),
                Map.entry("GIT_CONFIG_GLOBAL", NO_INPUT.toString()),
                Map.entry("GIT_CONFIG_NOSYSTEM", "1"),
                Map.entry("GIT_OPTIONAL_LOCKS", "0"),
                Map.entry("LC_ALL", "C.UTF-8"));
    }

    private Path bashStart() {
        return userHome.resolve("bash-start");
    }

    private void keepTheShellsOwnKillOut() throws IOException {
        Files.createDirectories(userHome);
        Files.writeString(bashStart(), "enable -n kill\n");
        Files.writeString(userHome.resolve(".zshenv"), "disable kill\n");
    }

    private void keepCurlOffTheNetwork() throws IOException {
        Files.writeString(userHome.resolve(".curlrc"), "unix-socket = \"" + root.resolve("no-network") + "\"\nlibcurl = \"" + postedByCurl() + "\"\n");
    }

    private Path postedByCurl() {
        return root.resolve("posted.c");
    }

    private String takeWhatCurlPosted() throws IOException {
        String posted = Files.exists(postedByCurl()) ? Files.readString(postedByCurl()) : "";
        Files.deleteIfExists(postedByCurl());
        return posted;
    }

    private String outputOf(RealShell shell, String command) throws IOException {
        Path output = root.resolve("output");
        Process process = startedIn(shell, command, output);
        awaitExitOf(process, command);
        return Files.readString(output, StandardCharsets.ISO_8859_1);
    }

    private Process startedIn(RealShell shell, String command, Path output) throws IOException {
        List<String> commandLine = shell.running(located(command));
        ProcessBuilder launch = new ProcessBuilder(commandLine).directory(copy.toFile()).redirectInput(NO_INPUT).redirectErrorStream(true)
                .redirectOutput(output.toFile());
        launch.environment().clear();
        launch.environment().putAll(environment);
        return launch.start();
    }

    private static void awaitExitOf(Process process, String command) throws IOException {
        try {
            if (!process.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                throw new IOException("The shell did not finish within " + Patience.FOR_REAL_WORK.toSeconds() + " seconds: " + command);
            }
        } catch (InterruptedException interrupted) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while the shell ran: " + command, interrupted);
        }
    }
}
