package io.github.ythibos.edi.adapter.process;

public enum Program {
    GIT("git"),
    GITLEAKS("gitleaks"),
    TMUX("tmux"),
    CLAUDE_CODE("claude"),
    MISE("mise"),
    GH("gh"),
    GLAB("glab"),
    SHELL("sh"),
    LAVISH("lavish-axi"),
    CMD("cmd.exe"),
    XDG_OPEN("xdg-open"),
    CHROME("chrome"),
    POWERSHELL("powershell.exe"),
    SPEECH("edi-speech");

    private final String executable;

    Program(String executable) {
        this.executable = executable;
    }

    public String executable() {
        return executable;
    }
}
