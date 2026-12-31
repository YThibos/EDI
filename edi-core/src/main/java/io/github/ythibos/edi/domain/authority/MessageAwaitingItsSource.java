package io.github.ythibos.edi.domain.authority;

import java.util.Objects;

import io.github.ythibos.edi.domain.primary.PromptId;

public record MessageAwaitingItsSource(NotTypedMessage message, PromptId prompt) {

    public MessageAwaitingItsSource {
        Objects.requireNonNull(message, "A message awaiting its source is a message.");
        Objects.requireNonNull(prompt, "A message awaiting its source knows the prompt id its hook carried, unnamed when Claude Code gave none.");
    }
}
