package io.github.ythibos.edi.domain.validation;

import java.util.Objects;

public record VerifyCommand(VerifyCheck check, String commandLine) {

    public VerifyCommand {
        Objects.requireNonNull(check, "A verify command is one of the checks Verify runs.");
        if (commandLine == null || commandLine.isBlank()) {
            throw new IllegalArgumentException("The " + check.word() + " check runs a command.");
        }
        commandLine = commandLine.strip();
    }
}
