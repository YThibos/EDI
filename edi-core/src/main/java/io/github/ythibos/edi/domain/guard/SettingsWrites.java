package io.github.ythibos.edi.domain.guard;

import java.util.Optional;
import java.util.function.Predicate;

import io.github.ythibos.edi.domain.rule.Rule;

public final class SettingsWrites {

    private static final String EXPANSION = "$";

    private SettingsWrites() {
    }

    public static Optional<GuardRefusal> refusalForWriting(String file, Predicate<String> underTheSettings) {
        return underTheSettings.test(file) ? refused() : Optional.empty();
    }

    public static Optional<GuardRefusal> refusalFor(String script, Predicate<String> underTheSettings) {
        return WrittenPaths.writtenBy(script).stream().anyMatch(target -> target.contains(EXPANSION) || underTheSettings.test(target))
                ? refused()
                : Optional.empty();
    }

    private static Optional<GuardRefusal> refused() {
        return Optional.of(new GuardRefusal(Rule.CLAUDE_SETTINGS, "a write under the copy's .claude directory",
                "a worker never writes under its copy's .claude directory, where a Claude Code"
                + " settings file could switch off the hooks that guard it; the captain changes those files (I-07)."));
    }
}
