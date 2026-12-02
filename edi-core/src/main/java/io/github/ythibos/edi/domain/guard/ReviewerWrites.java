package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.domain.rule.Rule;

public final class ReviewerWrites {

    private static final String STASH = "stash";
    private static final Set<String> HARMLESS_TARGETS = Set.of("/dev/null", "/dev/stdout", "/dev/stderr");
    private static final Set<String> FILE_CHANGERS = Set.of("rm", "rmdir", "mkdir", "unlink", "shred", "chmod", "chown", "chgrp", "patch", "mktemp",
            "unzip", "zip", "gzip", "gunzip", "wget");
    private static final Set<String> INTERPRETERS = Set.of("python", "python3", "perl", "ruby", "node", "php", "deno", "bun", "jshell", "groovy", "lua");
    private static final Set<String> FIND_WRITES = Set.of("-delete", "-fprint", "-fprint0", "-fprintf", "-fls");
    private static final Set<String> BUILDS = Set.of("mvn", "mvnw", "gradle", "gradlew", "npm", "npx", "pnpm", "yarn", "make", "cargo", "go");
    private static final Set<String> GIT_CHANGES = Set.of("add", "am", "apply", "checkout", "cherry-pick", "clean", "commit", "fetch", "gc", "init",
            "merge", "mv", "prune", "pull", "push", "rebase", "repack", "replace", "reset", "restore", "revert", "rm", "submodule", "switch",
            "update-index", "update-ref", "filter-branch");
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
            "a reviewer only reads: it writes no file, changes no repository, builds nothing and fixes nothing it judges; it reports its findings"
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
                || command.runs("git") && changesTheRepository(command.argumentTexts());
    }

    private static boolean writesAFile(ShellCommand command) {
        return FileWrites.targetsOf(command).stream().anyMatch(target -> !HARMLESS_TARGETS.contains(target));
    }

    private static boolean changesTheRepository(List<String> arguments) {
        int subcommand = subcommandIndexOf(arguments);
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
        return GIT_CHANGES.contains(name);
    }

    private static int subcommandIndexOf(List<String> arguments) {
        int index = 0;
        while (index < arguments.size() && arguments.get(index).startsWith("-")) {
            index += GIT_OPTIONS_WITH_VALUES.contains(arguments.get(index)) ? 2 : 1;
        }
        return index;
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
}
