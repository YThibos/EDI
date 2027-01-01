package io.github.ythibos.edi.testing.shell;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public record WhatTheShellDid(List<ProgramCall> calls, Map<Path, String> changedFiles, String output) {

    public boolean called(Predicate<ProgramCall> call) {
        return calls.stream().anyMatch(call);
    }

    public boolean changedAFile() {
        return !changedFiles.isEmpty();
    }

    public boolean changedAFileUnder(Path directory) {
        return changedFiles.keySet().stream().anyMatch(file -> file.startsWith(directory));
    }

    public boolean showed(String text) {
        return output.contains(text) || changedFiles.values().stream().anyMatch(content -> content.contains(text));
    }

    String inWords() {
        return "it called " + calls.stream().map(ProgramCall::inWords).toList() + ", changed " + changedFiles.keySet() + " and printed: " + output;
    }
}
