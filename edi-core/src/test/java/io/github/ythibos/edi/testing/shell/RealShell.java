package io.github.ythibos.edi.testing.shell;

import java.util.List;

import io.github.ythibos.edi.testing.InstalledPrograms;

public record RealShell(String name) {

    public static final RealShell BASH = new RealShell("bash");
    public static final RealShell ZSH = new RealShell("zsh");

    static final List<RealShell> EVERY_ONE = List.of(BASH, ZSH);

    private static final String DETACHED_FROM_THE_TERMINAL = "setsid";

    boolean isInstalled() {
        return InstalledPrograms.answers(DETACHED_FROM_THE_TERMINAL, name, "-c", "true");
    }

    List<String> running(String command) {
        return List.of(DETACHED_FROM_THE_TERMINAL, "--wait", name, "-c", command);
    }
}
