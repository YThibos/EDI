package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.rule.Rule;

public final class SettingsWrites {

    private static final String EXPANSION = "$";
    private static final Pattern EXPANSION_WORD = Pattern.compile("\\$(?:\\{[^}]*\\}|\\w+|\\(\\(?)?");

    private SettingsWrites() {
    }

    public static Optional<GuardRefusal> refusalForWriting(String file, Predicate<String> underTheSettings) {
        return underTheSettings.test(file) ? refused() : Optional.empty();
    }

    public static Optional<GuardRefusal> refusalFor(String script, Predicate<String> underTheSettings) {
        List<String> targets = WrittenPaths.writtenBy(script);
        if (targets.stream().anyMatch(underTheSettings)) {
            return refused();
        }
        return targets.stream().filter(target -> target.contains(EXPANSION)).findFirst().map(SettingsWrites::refusedAsUnresolved);
    }

    private static Optional<GuardRefusal> refused() {
        return Optional.of(new GuardRefusal(Rule.CLAUDE_SETTINGS, "a write under the copy's .claude directory",
                "a worker never writes under its copy's .claude directory, where a Claude Code"
                + " settings file could switch off the hooks that guard it; the captain changes those files (I-07)."));
    }

    private static GuardRefusal refusedAsUnresolved(String target) {
        String expansion = expansionIn(target);
        return new GuardRefusal(Rule.WRITE_TARGET_UNRESOLVED, "a write to " + target + ", which holds the expansion " + expansion,
                "the guard cannot resolve " + expansion + " to a path, so it cannot tell whether the write reaches the copy's .claude directory,"
                + " where a Claude Code settings file could switch off the hooks that guard it (I-07); write the literal path, or assign the"
                + " variable a literal value earlier on the same command line.");
    }

    private static String expansionIn(String target) {
        Matcher expansion = EXPANSION_WORD.matcher(target);
        return expansion.find() ? expansion.group() : EXPANSION;
    }
}
