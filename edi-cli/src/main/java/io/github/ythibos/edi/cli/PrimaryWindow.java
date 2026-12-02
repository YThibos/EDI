package io.github.ythibos.edi.cli;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PrimaryWindow {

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
        int opened = LocalPrograms.runAttached(newSession(launch), launch.directory(), Map.of());
        return insideTmux && opened == 0 ? switchTo(launch) : opened;
    }

    List<String> newSession(PrimaryLaunch launch) {
        List<String> command = new ArrayList<>(List.of("tmux", "new-session", "-d"));
        command.addAll(List.of("-s", launch.session(), "-c", launch.directory().toString(), "-e", homeVariable(), "-e", launch.launchKeyVariable()));
        command.addAll(List.of("env", upLaunch.environmentSetting()));
        command.addAll(launch.claude());
        command.addAll(terminalTitledBySessionName(launch.session()));
        if (!insideTmux) {
            command.addAll(attachTo(launch.session()));
        }
        return command;
    }

    private String homeVariable() {
        return DefaultHome.VARIABLE + "=" + home;
    }

    private static List<String> terminalTitledBySessionName(String session) {
        return List.of(";", "set-option", "-t", session, "set-titles", "on", ";", "set-option", "-t", session, "set-titles-string", "#S");
    }

    private static List<String> attachTo(String session) {
        return List.of(";", "attach-session", "-t", session);
    }

    private static int switchTo(PrimaryLaunch launch) {
        return LocalPrograms.runAttached(List.of("tmux", "switch-client", "-t", launch.session()), launch.directory(), Map.of());
    }
}
