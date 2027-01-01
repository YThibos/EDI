package io.github.ythibos.edi.testing.shell;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

public record JudgedGuard(String whatItRefuses, Function<String, Optional<String>> refusalFor, Predicate<WhatTheShellDid> didWhatItRefuses) {
}
