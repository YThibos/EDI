package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.rule.Rule;

public final class ReviewerWrites {

    private static final String STASH = "stash";
    private static final Set<String> HARMLESS_TARGETS = Set.of("/dev/null", "/dev/stdout", "/dev/stderr");
    private static final Set<String> FILE_CHANGERS = Set.of("rm", "rmdir", "mkdir", "unlink", "shred", "chmod", "chown", "chgrp", "patch", "mktemp",
            "unzip", "zip", "gzip", "gunzip", "wget");
    private static final Set<String> INTERPRETERS = Set.of("python", "python3", "perl", "ruby", "node", "php", "deno", "bun", "jshell", "groovy", "lua");
    private static final Set<String> FIND_WRITES = Set.of("-delete", "-fprint", "-fprint0", "-fprintf", "-fls");
    private static final Set<String> BUILDS = Set.of("mvn", "mvnw", "gradle", "gradlew", "npm", "npx", "pnpm", "yarn", "make", "cargo", "go");
    private static final Set<String> AWK = Set.of("awk", "gawk", "mawk", "nawk");
    private static final List<String> AWK_REDIRECTIONS = List.of(">", "|", "system(");
    private static final Set<String> CURL_DOWNLOADS = Set.of("--output", "--remote-name", "--remote-name-all");
    private static final Pattern CURL_SHORT_OPTIONS_DOWNLOADING = Pattern.compile("-[A-Za-z]*[oO][A-Za-z]*");
    private static final Set<String> FORGE_CLIS = Set.of("gh", "glab");
    private static final Set<String> FORGE_READS = Set.of("view", "list", "diff", "status", "checks");
    private static final String FORGE_API = "api";
    private static final Set<String> GIT_READS = Set.of("diff", "log", "show", "status", "blame", "rev-parse", "rev-list", "ls-files", "ls-tree",
            "cat-file", "grep", "merge-base", "describe", "shortlog", "for-each-ref", "show-ref");
    private static final Set<String> GIT_OPTIONS_OUTSIDE_THE_OUTPUT = Set.of("--output", "--open-files-in-pager");
    private static final String GIT_PAGER_OPTION = "-O";
    private static final Set<String> GIT_CONFIGURATION_OPTIONS = Set.of("-c", "--config-env");
    private static final Map<String, Set<String>> GIT_READS_ONLY_AS = Map.of(
            STASH, Set.of("list", "show"),
            "worktree", Set.of("list"),
            "notes", Set.of("list", "show"),
            "remote", Set.of("-v", "show", "get-url"),
            "config", Set.of("--get", "--get-all", "--get-regexp", "--list", "-l"));
    private static final Set<String> GIT_LISTINGS = Set.of("branch", "tag");
    private static final Set<String> LISTING_OPTIONS = Set.of("-a", "-r", "-v", "-vv", "-l", "--all", "--remotes", "--list", "--show-current",
            "--verbose");
    private static final Set<String> GIT_OPTIONS_WITH_VALUES = Set.of("-C", "-c", "--git-dir", "--work-tree", "--namespace");
    private static final GuardRefusal REFUSED = new GuardRefusal(Rule.REVIEWER_READS_ONLY, "a write by a reviewer",
            "a reviewer only reads: it writes no file, changes no repository and no forge, builds nothing and fixes nothing it judges; it reports its findings"
                    + " with edi review report.");

    private ReviewerWrites() {
    }

    public static Optional<GuardRefusal> refusalForWriting() {
        return Optional.of(REFUSED);
    }

    public static Optional<GuardRefusal> refusalFor(String script) {
        try {
            return ShellScript.commandsIn(script).stream().anyMatch(ReviewerWrites::changesSomething) ? refusalForWriting() : Optional.empty();
        } catch (UnreadableCommand unreadable) {
            return refusalForWriting();
        }
    }

    private static boolean changesSomething(ShellCommand command) {
        return writesAFile(command) || FILE_CHANGERS.contains(command.program()) || BUILDS.contains(command.program())
                || INTERPRETERS.contains(command.program()) || command.runs("find") && command.argumentTexts().stream().anyMatch(FIND_WRITES::contains)
                || AWK.contains(command.program()) && redirectsItsOutput(command.argumentTexts())
                || command.runs("curl") && downloadsToAFile(command.argumentTexts())
                || FORGE_CLIS.contains(command.program()) && changesTheForge(command.argumentTexts())
                || command.runs("git") && changesTheRepository(command.argumentTexts());
    }

    private static boolean writesAFile(ShellCommand command) {
        return FileWrites.targetsOf(command).stream().anyMatch(target -> !HARMLESS_TARGETS.contains(target));
    }

    private static boolean redirectsItsOutput(List<String> arguments) {
        return arguments.stream().anyMatch(argument -> AWK_REDIRECTIONS.stream().anyMatch(argument::contains));
    }

    private static boolean downloadsToAFile(List<String> arguments) {
        return arguments.stream().anyMatch(argument -> CURL_DOWNLOADS.contains(optionNameOf(argument))
                || CURL_SHORT_OPTIONS_DOWNLOADING.matcher(argument).matches());
    }

    private static String optionNameOf(String argument) {
        int joined = argument.indexOf('=');
        return joined < 0 ? argument : argument.substring(0, joined);
    }

    private static boolean changesTheForge(List<String> arguments) {
        List<String> subcommand = MergingCommands.positional(arguments).stream().limit(2).toList();
        if (subcommand.isEmpty()) {
            return false;
        }
        if (subcommand.getFirst().equals(FORGE_API)) {
            return !ForgeApiCall.of(arguments).reads();
        }
        return subcommand.stream().noneMatch(FORGE_READS::contains);
    }

    private static boolean changesTheRepository(List<String> arguments) {
        int subcommand = subcommandIndexOf(arguments);
        if (setsConfiguration(arguments.subList(0, Math.min(subcommand, arguments.size())))) {
            return true;
        }
        if (subcommand >= arguments.size()) {
            return false;
        }
        String name = arguments.get(subcommand);
        List<String> rest = arguments.subList(subcommand + 1, arguments.size());
        if (GIT_LISTINGS.contains(name)) {
            return !rest.stream().allMatch(ReviewerWrites::listsOnly);
        }
        if (GIT_READS_ONLY_AS.containsKey(name)) {
            return !readsOnly(name, rest);
        }
        return !GIT_READS.contains(name) || rest.stream().anyMatch(ReviewerWrites::writesOutsideTheOutput);
    }

    private static int subcommandIndexOf(List<String> arguments) {
        int index = 0;
        while (index < arguments.size() && arguments.get(index).startsWith("-")) {
            index += GIT_OPTIONS_WITH_VALUES.contains(arguments.get(index)) ? 2 : 1;
        }
        return index;
    }

    private static boolean setsConfiguration(List<String> options) {
        return options.stream().map(ReviewerWrites::optionNameOf).anyMatch(GIT_CONFIGURATION_OPTIONS::contains);
    }

    private static boolean listsOnly(String argument) {
        return LISTING_OPTIONS.contains(argument);
    }

    private static boolean readsOnly(String subcommand, List<String> rest) {
        if (rest.isEmpty()) {
            return !subcommand.equals(STASH);
        }
        return GIT_READS_ONLY_AS.get(subcommand).contains(rest.getFirst());
    }

    private static boolean writesOutsideTheOutput(String argument) {
        return GIT_OPTIONS_OUTSIDE_THE_OUTPUT.contains(optionNameOf(argument)) || argument.startsWith(GIT_PAGER_OPTION);
    }
}
