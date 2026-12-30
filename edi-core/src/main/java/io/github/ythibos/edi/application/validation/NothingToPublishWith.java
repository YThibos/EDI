package io.github.ythibos.edi.application.validation;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class NothingToPublishWith {

    private static final String LOCAL_REPOSITORIES_ONLY = "file";
    private static final String NO_LOGINS = "no-forge-logins";
    private static final List<String> FORGE_TOKENS = List.of("GH_TOKEN", "GITHUB_TOKEN", "GH_ENTERPRISE_TOKEN", "GITHUB_ENTERPRISE_TOKEN",
            "GITLAB_TOKEN", "GITLAB_ACCESS_TOKEN", "OAUTH_TOKEN");

    private NothingToPublishWith() {
    }

    static Map<String, String> environmentIn(Path stateDirectory) {
        String noLogins = stateDirectory.resolve(NO_LOGINS).toString();
        Map<String, String> environment = new HashMap<>(Map.of(
                "GIT_ALLOW_PROTOCOL", LOCAL_REPOSITORIES_ONLY,
                "GIT_TERMINAL_PROMPT", "0",
                "GH_CONFIG_DIR", noLogins,
                "GLAB_CONFIG_DIR", noLogins));
        FORGE_TOKENS.forEach(token -> environment.put(token, ""));
        return environment;
    }
}
