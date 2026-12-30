package io.github.ythibos.edi.domain.guard;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class NothingToPublishWith {

    private static final String LOCAL_REPOSITORIES_ONLY = "file";
    private static final List<String> FORGE_TOKENS = List.of("GH_TOKEN", "GITHUB_TOKEN", "GH_ENTERPRISE_TOKEN", "GITHUB_ENTERPRISE_TOKEN",
            "GITLAB_TOKEN", "GITLAB_ACCESS_TOKEN", "OAUTH_TOKEN");

    static final Set<String> VARIABLES = Set.copyOf(environmentWithLoginsIn("").keySet());

    private NothingToPublishWith() {
    }

    public static Map<String, String> environmentWithLoginsIn(String emptyDirectory) {
        Map<String, String> environment = new HashMap<>(Map.of(
                "GIT_ALLOW_PROTOCOL", LOCAL_REPOSITORIES_ONLY,
                "GIT_TERMINAL_PROMPT", "0",
                "GH_CONFIG_DIR", emptyDirectory,
                "GLAB_CONFIG_DIR", emptyDirectory));
        FORGE_TOKENS.forEach(token -> environment.put(token, ""));
        return environment;
    }
}
