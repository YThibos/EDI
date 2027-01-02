package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class ForgeLogins {

    public static final String NO_LOGINS = "no-forge-logins";

    static final List<String> TOKENS = List.of("GH_TOKEN", "GITHUB_TOKEN", "GH_ENTERPRISE_TOKEN", "GITHUB_ENTERPRISE_TOKEN",
            "GITLAB_TOKEN", "GITLAB_ACCESS_TOKEN", "OAUTH_TOKEN");

    private static final List<String> ASKPASS_PROGRAMS = List.of("GIT_ASKPASS", "SSH_ASKPASS");
    private static final List<String> SSH_AGENT_AND_COMMANDS = List.of("SSH_AUTH_SOCK", "GIT_SSH", "GIT_SSH_COMMAND");

    private ForgeLogins() {
    }

    public static List<String> inherited() {
        return Stream.of(TOKENS, ASKPASS_PROGRAMS, SSH_AGENT_AND_COMMANDS).flatMap(List::stream).toList();
    }

    public static Map<String, String> readFrom(String emptyDirectory) {
        return Map.of(
                "GIT_TERMINAL_PROMPT", "0",
                "GH_CONFIG_DIR", emptyDirectory,
                "GLAB_CONFIG_DIR", emptyDirectory);
    }
}
