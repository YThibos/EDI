package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;
import java.util.Set;

final class GitReads {

    private static final String DIRECTORY_OPTION = "-C";
    private static final Set<String> READING_OPTIONS = Set.of(DIRECTORY_OPTION, "--no-pager", "-P", "--version");
    private static final Set<String> READING_SUBCOMMANDS = Set.of("diff", "log", "show", "status", "blame", "rev-parse", "rev-list", "ls-files",
            "ls-tree", "cat-file", "grep", "merge-base", "describe", "shortlog", "for-each-ref", "show-ref");
    private static final Set<String> OPTIONS_OUTSIDE_THE_OUTPUT = Set.of("--output", "--open-files-in-pager");
    private static final String PAGER_OPTION = "-O";
    private static final String STASH = "stash";
    private static final Map<String, Set<String>> READS_ONLY_AS = Map.of(
            STASH, Set.of("list", "show"),
            "worktree", Set.of("list"),
            "notes", Set.of("list", "show"),
            "remote", Set.of("-v", "show", "get-url"),
            "config", Set.of("--get", "--get-all", "--get-regexp", "--list", "-l"));
    private static final Set<String> LISTINGS = Set.of("branch", "tag");
    private static final Set<String> LISTING_OPTIONS = Set.of("-a", "-r", "-v", "-vv", "-l", "--all", "--remotes", "--list", "--show-current",
            "--verbose");

    private GitReads() {
    }

    static boolean readsOnly(List<String> arguments) {
        int subcommand = subcommandIndexOf(arguments);
        if (!takesOnlyReadingOptions(arguments.subList(0, Math.min(subcommand, arguments.size())))) {
            return false;
        }
        return subcommand >= arguments.size() || subcommandReads(arguments.get(subcommand), arguments.subList(subcommand + 1, arguments.size()));
    }

    private static int subcommandIndexOf(List<String> arguments) {
        int index = 0;
        while (index < arguments.size() && arguments.get(index).startsWith("-")) {
            index += arguments.get(index).equals(DIRECTORY_OPTION) ? 2 : 1;
        }
        return index;
    }

    private static boolean takesOnlyReadingOptions(List<String> leading) {
        return leading.stream().filter(word -> word.startsWith("-")).allMatch(READING_OPTIONS::contains);
    }

    private static boolean subcommandReads(String subcommand, List<String> rest) {
        if (LISTINGS.contains(subcommand)) {
            return LISTING_OPTIONS.containsAll(rest);
        }
        if (READS_ONLY_AS.containsKey(subcommand)) {
            return readsOnlyAs(subcommand, rest);
        }
        return READING_SUBCOMMANDS.contains(subcommand) && rest.stream().noneMatch(GitReads::writesOutsideTheOutput);
    }

    private static boolean readsOnlyAs(String subcommand, List<String> rest) {
        if (rest.isEmpty()) {
            return !subcommand.equals(STASH);
        }
        return READS_ONLY_AS.get(subcommand).contains(rest.getFirst());
    }

    private static boolean writesOutsideTheOutput(String argument) {
        int joined = argument.indexOf('=');
        return OPTIONS_OUTSIDE_THE_OUTPUT.contains(joined < 0 ? argument : argument.substring(0, joined)) || argument.startsWith(PAGER_OPTION);
    }
}
