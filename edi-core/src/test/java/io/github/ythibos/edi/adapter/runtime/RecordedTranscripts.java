package io.github.ythibos.edi.adapter.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

import io.github.ythibos.edi.domain.worker.LimitStop;
import tools.jackson.databind.json.JsonMapper;

public final class RecordedTranscripts {

    private static final ClaudeTranscript TRANSCRIPTS = new ClaudeTranscript(new JsonMapper());

    private RecordedTranscripts() {
    }

    public static Path copiedInto(Path directory, String fixture) {
        Path copy = directory.resolve(fixture);
        try (InputStream recorded = RecordedTranscripts.class.getResourceAsStream("/claude-transcript/" + fixture)) {
            Files.write(copy, recorded.readAllBytes());
            return copy;
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    public static Optional<LimitStop> usageLimitStopIn(String transcript, Instant since) {
        return transcript == null ? Optional.empty() : TRANSCRIPTS.usageLimitStop(Path.of(transcript), since);
    }
}
