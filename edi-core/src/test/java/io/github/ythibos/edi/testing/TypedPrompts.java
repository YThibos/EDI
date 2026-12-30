package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

public final class TypedPrompts {

    private static final JsonMapper JSON = new JsonMapper();

    private TypedPrompts() {
    }

    public static String payload(Path home, UUID session, String fields) {
        ObjectNode payload = (ObjectNode) JSON.readTree(fields);
        payload.put("session_id", session.toString());
        if (payload.has("prompt") && !payload.has("transcript_path")) {
            recordedAsTyped(home.resolve("typed-prompts").resolve(session + ".jsonl"), payload);
        }
        return JSON.writeValueAsString(payload);
    }

    private static void recordedAsTyped(Path transcript, ObjectNode payload) {
        String promptId = UUID.randomUUID().toString();
        ObjectNode entry = JSON.createObjectNode();
        entry.put("type", "user");
        entry.put("promptId", promptId);
        entry.put("promptSource", "typed");
        entry.put("turnOrigin", "human");
        entry.putObject("origin").put("kind", "human");
        entry.putObject("message").put("role", "user").put("content", payload.path("prompt").asString(""));
        append(transcript, JSON.writeValueAsString(entry));
        payload.put("prompt_id", promptId);
        payload.put("transcript_path", transcript.toString());
    }

    private static void append(Path transcript, String line) {
        try {
            Files.createDirectories(transcript.getParent());
            Files.writeString(transcript, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }
}
