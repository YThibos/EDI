package io.github.ythibos.edi.cli;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PrimaryWindow {

    private static final String TAKES_THE_LAUNCH_KEY_FROM_ITS_FILE = "tmux source-file \"$1\"; status=$?; rm -f \"$1\"; [ \"$status\" -eq 0 ] || exit \"$status\"; "
            + "eval \"$(tmux show-environment -s -t \"$2\" " + ClaudeSession.PRIMARY_LAUNCH_KEY + ")\"; shift 2; exec \"$@\"";

    private static final String HAND_OVER_FILE = "primary-launch.handover";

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
        int started = startSession(launch);
        return started != 0 ? started : LocalPrograms.runAttached(clientJoining(launch), launch.directory(), Map.of());
    }

    Path writtenLaunchKey(PrimaryLaunch launch) {
        String setting = environmentSetting(launch);
        Path file = home.resolve("state").resolve(HAND_OVER_FILE);
        try {
            Files.deleteIfExists(file);
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            Files.writeString(file, setting);
            return file;
        } catch (IOException unwritable) {
            throw new CommandFailure("The primary session's launch key could not be written for its session to take: " + unwritable.getMessage());
        }
    }

    List<String> newSession(PrimaryLaunch launch, Path launchKeyFile) {
        List<String> command = new ArrayList<>(List.of("tmux", "new-session", "-d"));
        command.addAll(List.of("-s", launch.session(), "-c", launch.directory().toString(), "-e", homeVariable()));
        command.addAll(List.of("sh", "-c", TAKES_THE_LAUNCH_KEY_FROM_ITS_FILE, "edi-primary", launchKeyFile.toString(), launch.session()));
        command.addAll(List.of("env", upLaunch.environmentSetting()));
        command.addAll(launch.claude());
        command.addAll(terminalTitledBySessionName(launch.session()));
        return command;
    }

    List<String> clientJoining(PrimaryLaunch launch) {
        return List.of("tmux", insideTmux ? "switch-client" : "attach-session", "-t", launch.session());
    }

    private int startSession(PrimaryLaunch launch) {
        Path launchKeyFile = writtenLaunchKey(launch);
        int outcome = 1;
        try {
            outcome = LocalPrograms.runAttached(newSession(launch, launchKeyFile), launch.directory(), Map.of());
        } finally {
            if (outcome != 0) {
                deleted(launchKeyFile);
            }
        }
        return outcome;
    }

    private static String environmentSetting(PrimaryLaunch launch) {
        return "set-environment -t " + quoted(launch.session()) + " " + ClaudeSession.PRIMARY_LAUNCH_KEY + " " + quoted(launch.launchKey()) + "\n";
    }

    private static String quoted(String word) {
        if (word.contains("'") || word.contains("\n")) {
            throw new CommandFailure("EDI core gave the primary session a name or a launch key that tmux cannot be told in one quoted word.");
        }
        return "'" + word + "'";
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
