package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import io.github.ythibos.edi.domain.rule.Rule;

public final class SettingsWrites {

    private static final String WORKING_DIRECTORY = "$PWD";
    private static final String WORKING_DIRECTORY_IN_BRACES = "${PWD}";
    private static final String CURRENT_DIRECTORY = ".";
    private static final String EXPANSION = "$";

    private SettingsWrites() {
    }

    public static Optional<GuardRefusal> refusalForWriting(String file, Predicate<String> underTheSettings) {
        return underTheSettings.test(file) ? refused() : Optional.empty();
    }

    public static Optional<GuardRefusal> refusalFor(String script, Predicate<String> underTheSettings) {
        try {
            return ShellScript.commandsIn(script).stream().anyMatch(command -> writesTheSettings(command, underTheSettings)) ? refused() : Optional.empty();
        } catch (UnreadableCommand unreadable) {
            return Optional.empty();
        }
    }

    private static boolean writesTheSettings(ShellCommand command, Predicate<String> underTheSettings) {
        return FileWrites.targetsOf(command).stream().map(SettingsWrites::withTheWorkingDirectoryRead)
                .anyMatch(target -> target.contains(EXPANSION) || underTheSettings.test(target));
    }

    private static String withTheWorkingDirectoryRead(String word) {
        for (String form : List.of(WORKING_DIRECTORY_IN_BRACES, WORKING_DIRECTORY)) {
            if (word.equals(form) || word.startsWith(form + "/")) {
                return CURRENT_DIRECTORY + word.substring(form.length());
            }
        }
        return word;
    }

    private static Optional<GuardRefusal> refused() {
        return Optional.of(new GuardRefusal(Rule.CLAUDE_SETTINGS, "a write under the copy's .claude directory",
                "a worker never writes under its copy's .claude directory, where a Claude Code"
                + " settings file could switch off the hooks that guard it; the captain changes those files (I-07)."));
    }
}
