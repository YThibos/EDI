package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.rule.Rule;

public final class SettingsWrites {

    private static final String ARITHMETIC = "$((";
    private static final String SUBSTITUTION = "$(";
    private static final Pattern NAMED_EXPANSION = Pattern.compile("\\$\\(\\(|\\$\\(|\\$\\{?([A-Za-z_]\\w*|[0-9]+)");
    private static final Pattern ANY_EXPANSION = Pattern.compile("\\$[A-Za-z_0-9!$?*@#=^~+<{(\\[\\-]");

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
        return unresolvedAmong(targets).map(SettingsWrites::refusedAsUnresolved);
    }

    private static Optional<GuardRefusal> refused() {
        return Optional.of(new GuardRefusal(Rule.CLAUDE_SETTINGS, "a write under the copy's .claude directory",
                "a worker never writes under its copy's .claude directory, where a Claude Code"
                + " settings file could switch off the hooks that guard it; the captain changes those files (I-07)."));
    }

    private static Optional<String> unresolvedAmong(List<String> targets) {
        return targets.stream().filter(target -> NAMED_EXPANSION.matcher(target).find()).findFirst()
                .or(() -> targets.stream().filter(target -> ANY_EXPANSION.matcher(target).find()).findFirst());
    }

    private static GuardRefusal refusedAsUnresolved(String target) {
        return new GuardRefusal(Rule.WRITE_TARGET_UNRESOLVED, "a write to a path the guard cannot resolve",
                "the target holds " + expansionIn(target) + ", which the guard cannot resolve to a path, so it cannot tell whether the write reaches"
                + " the copy's .claude directory, where a Claude Code settings file could switch off the hooks that guard it (I-07); write the"
                + " literal path, or assign the variable one literal value at the start of the command line.");
    }

    private static String expansionIn(String target) {
        Matcher expansion = NAMED_EXPANSION.matcher(target);
        if (!expansion.find()) {
            return "an expansion";
        }
        return switch (expansion.group()) {
            case ARITHMETIC -> "an arithmetic expansion";
            case SUBSTITUTION -> "a command substitution";
            default -> "the expansion of the variable " + expansion.group(1);
        };
    }
}
