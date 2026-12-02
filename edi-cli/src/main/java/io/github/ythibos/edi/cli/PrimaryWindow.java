package io.github.ythibos.edi.cli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PrimaryWindow {

    private static final String TAKES_THE_LAUNCH_KEY_FROM_ITS_FILE = ClaudeSession.PRIMARY_LAUNCH_KEY + "=$(cat \"$1\") && rm -f \"$1\" || exit; export "
            + ClaudeSession.PRIMARY_LAUNCH_KEY + "; shift; exec \"$@\"";

    private final boolean insideTmux;
    private final Path home;
    private final UpLaunch upLaunch;

    PrimaryWindow(Map<String, String> environment, Path home, UpLaunch upLaunch) {
        String tmux = environment.get("TMUX");
        this.insideTmux = tmux != null && !tmux.isBlank();
        this.home = home;
        this.upLaunch = upLaunch;
    }

    int open(PrimaryLaunch launch) {
        Path launchKeyFile = writtenLaunchKey(launch);
        try {
            return openingSteps(launch, launchKeyFile).stream()
                    .mapToInt(step -> LocalPrograms.runAttached(step, launch.directory(), Map.of()))
                    .filter(outcome -> outcome != 0)
                    .findFirst()
                    .orElse(0);
        } finally {
            deleted(launchKeyFile);
        }
    }

    Path writtenLaunchKey(PrimaryLaunch launch) {
        try {
            Path file = Files.createTempFile(home.resolve("state"), "primary-launch-", ".handover");
            Files.writeString(file, launch.launchKey());
            return file;
        } catch (IOException unwritable) {
            throw new CommandFailure("The primary session's launch key could not be written for its session to take: " + unwritable.getMessage());
        }
    }

    List<List<String>> openingSteps(PrimaryLaunch launch, Path launchKeyFile) {
        return List.of(newSession(launch, launchKeyFile), clientJoining(launch));
    }

    List<String> newSession(PrimaryLaunch launch, Path launchKeyFile) {
        List<String> command = new ArrayList<>(List.of("tmux", "new-session", "-d"));
        command.addAll(List.of("-s", launch.session(), "-c", launch.directory().toString(), "-e", homeVariable()));
        command.addAll(List.of("sh", "-c", TAKES_THE_LAUNCH_KEY_FROM_ITS_FILE, "edi-primary", launchKeyFile.toString()));
        command.addAll(List.of("env", upLaunch.environmentSetting()));
        command.addAll(launch.claude());
        command.addAll(terminalTitledBySessionName(launch.session()));
        return command;
    }

    private List<String> clientJoining(PrimaryLaunch launch) {
        return List.of("tmux", insideTmux ? "switch-client" : "attach-session", "-t", launch.session());
    }

    private String homeVariable() {
        return DefaultHome.VARIABLE + "=" + home;
    }

    private static List<String> terminalTitledBySessionName(String session) {
        return List.of(";", "set-option", "-t", session, "set-titles", "on", ";", "set-option", "-t", session, "set-titles-string", "#S");
    }

    private static void deleted(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException undeletable) {
            throw new CommandFailure("The primary session's launch key file " + file + " could not be deleted: " + undeletable.getMessage());
        }
    }
}
