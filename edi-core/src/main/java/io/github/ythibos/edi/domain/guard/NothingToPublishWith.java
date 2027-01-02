package io.github.ythibos.edi.domain.guard;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class NothingToPublishWith {

    private static final String LOCAL_REPOSITORIES_ONLY = "file";

    static final Set<String> VARIABLES = Set.copyOf(environmentWithLoginsIn("").keySet());

    private NothingToPublishWith() {
    }

    public static Map<String, String> environmentWithLoginsIn(String emptyDirectory) {
        Map<String, String> environment = new HashMap<>(ForgeLogins.readFrom(emptyDirectory));
        environment.put("GIT_ALLOW_PROTOCOL", LOCAL_REPOSITORIES_ONLY);
        ForgeLogins.TOKENS.forEach(token -> environment.put(token, ""));
        return environment;
    }
}
