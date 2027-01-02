package io.github.ythibos.edi.adapter.runtime;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.port.WorkerRuntime.Login;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public class ClaudeWorkspaceTrust {

    private static final String PROJECTS = "projects";
    private static final String TRUST_ACCEPTED = "hasTrustDialogAccepted";

    private final ClaudeLoginFiles logins;
    private final JsonMapper json;

    public ClaudeWorkspaceTrust(ClaudeLoginFiles logins, JsonMapper json) {
        this.logins = logins;
        this.json = json;
    }

    public synchronized void trust(List<Path> directories, Login login) {
        Path configFile = logins.globalConfigurationOf(login);
        requireAConfigurationToRecordIn(configFile, directories, login);
        ObjectNode config = (ObjectNode) json.readTree(contentOf(configFile));
        List<String> untrusted = directories.stream().map(ClaudeWorkspaceTrust::nameClaudeCodeKnowsItBy).filter(name -> !isTrusted(config, name)).toList();
        if (!untrusted.isEmpty()) {
            untrusted.forEach(name -> projectEntry(config, name).put(TRUST_ACCEPTED, true));
            replace(configFile, json.writerWithDefaultPrettyPrinter().writeValueAsString(config));
        }
    }

    private static void requireAConfigurationToRecordIn(Path configFile, List<Path> directories, Login login) {
        if (!Files.isRegularFile(configFile)) {
            throw new Refusal(Rule.CLAUDE_LOGIN, "The Claude login " + login.name() + " has no global configuration " + configFile + " to record its trust in "
                    + directories.stream().map(Path::toString).collect(Collectors.joining(" and ")) + ".");
        }
    }

    private static String nameClaudeCodeKnowsItBy(Path directory) {
        try {
            return directory.toRealPath().toString();
        } catch (IOException unresolvable) {
            throw new UncheckedIOException(unresolvable);
        }
    }

    private static boolean isTrusted(ObjectNode config, String name) {
        return config.path(PROJECTS).path(name).path(TRUST_ACCEPTED).asBoolean(false);
    }

    private static ObjectNode projectEntry(ObjectNode config, String name) {
        JsonNode projects = config.path(PROJECTS);
        ObjectNode entries = projects.isObject() ? (ObjectNode) projects : config.putObject(PROJECTS);
        JsonNode entry = entries.path(name);
        return entry.isObject() ? (ObjectNode) entry : entries.putObject(name);
    }

    private static String contentOf(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static void replace(Path file, String content) {
        try {
            Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(file);
            Path written = Files.createTempFile(file.getParent(), file.getFileName() + "-", ".tmp");
            Files.writeString(written, content, StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(written, permissions);
            Files.move(written, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }
}
