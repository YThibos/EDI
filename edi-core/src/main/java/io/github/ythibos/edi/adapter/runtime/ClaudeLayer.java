package io.github.ythibos.edi.adapter.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;

import io.github.ythibos.edi.domain.worker.LaunchKind;

final class ClaudeLayer implements RuntimeHintsRegistrar {

    static final String WORKER_SETTINGS = "claude/worker/settings.json";
    static final String WORKER_SYSTEM_PROMPT = "claude/worker/system-prompt.md";
    static final String REVIEWER_SETTINGS = "claude/reviewer/settings.json";
    static final String REVIEWER_SYSTEM_PROMPT = "claude/reviewer/system-prompt.md";
    static final String END_TO_END_SETTINGS = "claude/end-to-end/settings.json";
    static final String END_TO_END_SYSTEM_PROMPT = "claude/end-to-end/system-prompt.md";

    @Override
    public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
        hints.resources().registerPattern(WORKER_SETTINGS).registerPattern(WORKER_SYSTEM_PROMPT).registerPattern(REVIEWER_SETTINGS)
                .registerPattern(REVIEWER_SYSTEM_PROMPT).registerPattern(END_TO_END_SETTINGS).registerPattern(END_TO_END_SYSTEM_PROMPT);
    }

    static String settingsOf(LaunchKind kind) {
        return switch (kind) {
            case REVIEW -> REVIEWER_SETTINGS;
            case END_TO_END -> END_TO_END_SETTINGS;
            case DISPATCH, RESUME, FRESH -> WORKER_SETTINGS;
        };
    }

    static String systemPromptOf(LaunchKind kind) {
        return read(switch (kind) {
            case REVIEW -> REVIEWER_SYSTEM_PROMPT;
            case END_TO_END -> END_TO_END_SYSTEM_PROMPT;
            case DISPATCH, RESUME, FRESH -> WORKER_SYSTEM_PROMPT;
        });
    }

    static String read(String resource) {
        try (InputStream content = ClaudeLayer.class.getClassLoader().getResourceAsStream(resource)) {
            if (content == null) {
                throw new IllegalStateException(resource + " is missing from the core's resources.");
            }
            return new String(content.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
