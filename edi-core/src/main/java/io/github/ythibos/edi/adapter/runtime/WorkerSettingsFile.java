package io.github.ythibos.edi.adapter.runtime;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

final class WorkerSettingsFile {

    private static final String FILE_NAME = "claude-settings.json";
    private static final String BARE_EDI = "edi ";
    private static final String COMMAND = "command";

    private WorkerSettingsFile() {
    }

    static Path writtenInto(Path stateDirectory, String layer, Path edi, JsonMapper json) {
        try {
            Files.createDirectories(stateDirectory);
            Path settings = stateDirectory.resolve(FILE_NAME);
            Files.writeString(settings, json.writeValueAsString(withCommandsCalling(edi, json.readTree(ClaudeLayer.read(layer)))),
                    StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(settings, PosixFilePermissions.fromString("rw-------"));
            return settings;
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private static JsonNode withCommandsCalling(Path edi, JsonNode settings) {
        callEdiAt(edi, settings.path("statusLine"));
        for (JsonNode event : settings.path("hooks").values()) {
            for (JsonNode matcher : event.values()) {
                matcher.path("hooks").values().forEach(hook -> callEdiAt(edi, hook));
            }
        }
        return settings;
    }

    private static void callEdiAt(Path edi, JsonNode caller) {
        String command = caller.path(COMMAND).asString("");
        if (command.startsWith(BARE_EDI)) {
            ((ObjectNode) caller).put(COMMAND, quoted(edi.toString()) + command.substring(BARE_EDI.length() - 1));
        }
    }

    private static String quoted(String word) {
        return "'" + word.replace("'", "'\\''") + "'";
    }
}
