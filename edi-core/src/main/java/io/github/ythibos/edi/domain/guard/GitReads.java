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
    private static final String LONG_OPTION = "--";
    private static final String SHORT_OPTION = "-";
    private static final char PAGER_LETTER = 'O';
    private static final String STASH = "stash";
    private static final String REMOTE = "remote";
    private static final List<String> REMOTES_LISTED_WITH_THEIR_ADDRESSES = List.of("-v");
    private static final Map<String, Set<String>> READS_ONLY_AS = Map.of(
            STASH, Set.of("list", "show"),
            "worktree", Set.of("list"),
            "notes", Set.of("list", "show"),
            REMOTE, Set.of("show", "get-url"),
            "config", Set.of("--get", "--get-all", "--get-regexp", "--list", "-l"));
    private static final Set<String> LISTINGS = Set.of("branch", "tag");
    private static final Set<String> LISTING_OPTIONS = Set.of("-a", "-r", "-v", "-vv", "-l", "--all", "--remotes", "--list", "--show-current",
            "--verbose");

    private GitReads() {
    }

    static boolean areMadeBy(ShellCommand git) {
        try {
            return areMadeWith(git.argumentsSpreadByTheirBraces());
        } catch (UntraceablePaths tooManyWords) {
            return false;
        }
    }

    private static boolean areMadeWith(List<ShellWord> words) {
        List<String> arguments = words.stream().map(ShellWord::text).toList();
        return readsOnly(arguments) && words.stream().limit(subcommandIndexOf(arguments)).noneMatch(ShellWord::splitByTheShell);
    }

    static boolean readsOnly(List<String> arguments) {
        int subcommand = subcommandIndexOf(arguments);
        if (!takesOnlyReadingOptions(arguments.subList(0, Math.min(subcommand, arguments.size())))) {
            return false;
        }
        if (subcommand >= arguments.size()) {
            return true;
        }
        List<String> rest = arguments.subList(subcommand + 1, arguments.size());
        return subcommandReads(arguments.get(subcommand), rest) && rest.stream().noneMatch(GitReads::writesOutsideTheOutput);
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
        return READING_SUBCOMMANDS.contains(subcommand);
    }

    private static boolean readsOnlyAs(String subcommand, List<String> rest) {
        if (rest.isEmpty()) {
            return !subcommand.equals(STASH);
        }
        if (rest.equals(REMOTES_LISTED_WITH_THEIR_ADDRESSES)) {
            return subcommand.equals(REMOTE);
        }
        return READS_ONLY_AS.get(subcommand).contains(rest.getFirst());
    }

    private static boolean writesOutsideTheOutput(String argument) {
        if (argument.startsWith(LONG_OPTION)) {
            return abbreviatesAnOptionOutsideTheOutput(argument);
        }
        return argument.startsWith(SHORT_OPTION) && argument.indexOf(PAGER_LETTER) > 0;
    }

    private static boolean abbreviatesAnOptionOutsideTheOutput(String argument) {
        int joined = argument.indexOf('=');
        String name = joined < 0 ? argument : argument.substring(0, joined);
        return name.length() > LONG_OPTION.length() && OPTIONS_OUTSIDE_THE_OUTPUT.stream().anyMatch(option -> option.startsWith(name));
    }
}
