package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import io.github.ythibos.edi.domain.rule.Rule;

public final class ReadingPrograms {

    private static final Predicate<ShellCommand> WHATEVER_IT_IS_GIVEN = _ -> true;
    private static final Set<String> HARMLESS_TARGETS = Set.of("/dev/null", "/dev/stdout", "/dev/stderr");
    private static final Set<String> FIND_WRITES_OR_RUNS = Set.of("-delete", "-fprint", "-fprint0", "-fprintf", "-fls", "-exec", "-execdir", "-ok",
            "-okdir");
    private static final ReadingOptions RIPGREP_READING_OPTIONS = new ReadingOptions("iSswxvnNlcoHIFPULuaq0.bphV", "efgtTABCmjEMrd",
            Set.of("--ignore-case", "--smart-case", "--case-sensitive", "--word-regexp", "--line-regexp", "--invert-match", "--line-number",
                    "--no-line-number", "--files-with-matches", "--files-without-match", "--count", "--count-matches", "--only-matching",
                    "--with-filename", "--no-filename", "--heading", "--no-heading", "--fixed-strings", "--pcre2", "--multiline",
                    "--multiline-dotall", "--follow", "--hidden", "--no-ignore", "--no-ignore-vcs", "--no-ignore-dot", "--no-ignore-parent",
                    "--no-ignore-global", "--no-ignore-exclude", "--no-ignore-files", "--unrestricted", "--text", "--null", "--null-data",
                    "--quiet", "--files", "--type-list", "--json", "--vimgrep", "--column", "--no-column", "--byte-offset", "--trim", "--stats",
                    "--pretty", "--binary", "--crlf", "--one-file-system", "--passthru", "--no-config", "--no-messages",
                    "--glob-case-insensitive", "--include-zero", "--max-columns-preview", "--no-unicode", "--version", "--help"),
            Set.of("--regexp", "--file", "--glob", "--iglob", "--type", "--type-not", "--type-add", "--after-context", "--before-context",
                    "--context", "--max-count", "--threads", "--encoding", "--max-columns", "--replace", "--max-depth", "--max-filesize",
                    "--sort", "--sortr", "--color", "--path-separator", "--context-separator", "--engine"));
    private static final ReadingOptions SORT_READING_OPTIONS = new ReadingOptions("bdfgiMhnRrVcCmsuz", "ktS",
            Set.of("--ignore-leading-blanks", "--dictionary-order", "--ignore-case", "--general-numeric-sort", "--ignore-nonprinting", "--month-sort",
                    "--human-numeric-sort", "--numeric-sort", "--random-sort", "--reverse", "--version-sort", "--check", "--merge", "--stable",
                    "--unique", "--zero-terminated", "--debug"),
            Set.of("--key", "--field-separator", "--buffer-size", "--sort", "--parallel"));
    private static final ReadingOptions UNIQ_READING_OPTIONS = new ReadingOptions("cdDiuz", "fsw",
            Set.of("--count", "--repeated", "--all-repeated", "--ignore-case", "--unique", "--zero-terminated", "--group"),
            Set.of("--skip-fields", "--skip-chars", "--check-chars"));
    private static final ReadingOptions FILE_READING_OPTIONS = new ReadingOptions("bhikLNnrsz0E", "eFfmP",
            Set.of("--brief", "--mime", "--mime-type", "--mime-encoding", "--keep-going", "--dereference", "--no-dereference", "--no-pad",
                    "--no-buffer", "--raw", "--special-files", "--uncompress", "--print0", "--extension", "--apple"),
            Set.of("--exclude", "--separator", "--files-from", "--magic-file", "--parameter"));
    private static final Set<String> TEST_OPERATORS = Set.of("-b", "-c", "-d", "-e", "-f", "-g", "-h", "-k", "-p", "-r", "-s", "-t", "-u", "-w",
            "-x", "-G", "-L", "-N", "-O", "-S", "-z", "-n", "-eq", "-ne", "-lt", "-le", "-gt", "-ge");
    private static final String OPTION = "-";
    private static final String VARIABLE_ASSIGNMENT = "-v";
    private static final String COMMAND_STRING = "-c";
    private static final List<String> REVIEW_REPORT = List.of("review", "report");
    private static final Map<String, Predicate<ShellCommand>> READING_PROGRAMS = Map.ofEntries(
            Map.entry("git", command -> GitReads.readsOnly(command.argumentTexts())),
            Map.entry("cat", WHATEVER_IT_IS_GIVEN),
            Map.entry("head", WHATEVER_IT_IS_GIVEN),
            Map.entry("tail", WHATEVER_IT_IS_GIVEN),
            Map.entry("ls", WHATEVER_IT_IS_GIVEN),
            Map.entry("find", command -> command.argumentTexts().stream().noneMatch(FIND_WRITES_OR_RUNS::contains)),
            Map.entry("grep", WHATEVER_IT_IS_GIVEN),
            Map.entry("rg", command -> RIPGREP_READING_OPTIONS.readIn(command.argumentTexts()).isPresent()),
            Map.entry("wc", WHATEVER_IT_IS_GIVEN),
            Map.entry("sort", command -> SORT_READING_OPTIONS.readIn(command.argumentTexts()).isPresent()),
            Map.entry("uniq", ReadingPrograms::uniqWritesNoOutputFile),
            Map.entry("cut", WHATEVER_IT_IS_GIVEN),
            Map.entry("tr", WHATEVER_IT_IS_GIVEN),
            Map.entry("diff", WHATEVER_IT_IS_GIVEN),
            Map.entry("sed", command -> !SedProgram.writesOrRuns(command.argumentTexts())),
            Map.entry("awk", command -> !AwkProgram.writesOrRuns(command.argumentTexts())),
            Map.entry("jq", WHATEVER_IT_IS_GIVEN),
            Map.entry("stat", WHATEVER_IT_IS_GIVEN),
            Map.entry("file", command -> FILE_READING_OPTIONS.readIn(command.argumentTexts()).isPresent()),
            Map.entry("echo", WHATEVER_IT_IS_GIVEN),
            Map.entry("printf", ReadingPrograms::assignsNoVariable),
            Map.entry("cd", WHATEVER_IT_IS_GIVEN),
            Map.entry("pwd", WHATEVER_IT_IS_GIVEN),
            Map.entry("test", ReadingPrograms::asksOnlyAboutFilesAndValues),
            Map.entry("[", ReadingPrograms::asksOnlyAboutFilesAndValues),
            Map.entry("sh", ReadingPrograms::runsOnlyACommandString),
            Map.entry("bash", ReadingPrograms::runsOnlyACommandString),
            Map.entry("edi", ReadingPrograms::reportsTheReview));
    private static final GuardRefusal REFUSED = new GuardRefusal(Rule.REVIEWER_READS_ONLY, "a write by a reviewer",
            "a reviewer only reads: its shell runs only reading programs, it writes no file, changes no repository and no forge, builds nothing"
                    + " and fixes nothing it judges; it reports its findings with edi review report.");
    private static final String OPEN_EXPANSIONS = "$*?[{(";
    private static final String ARITHMETIC = "$((";
    private static final char ESCAPE = '\\';

    private ReadingPrograms() {
    }

    public static Optional<GuardRefusal> refusalForWriting() {
        return Optional.of(REFUSED);
    }

    public static Optional<GuardRefusal> refusalFor(String script) {
        try {
            return scriptOnlyReads(script) ? Optional.empty() : refusalForWriting();
        } catch (UnreadableCommand unreadable) {
            return refusalForWriting();
        }
    }

    private static boolean scriptOnlyReads(String script) {
        return PlainScripts.keepToAPlainGrammar(script) && ShellScript.commandsIn(script).stream().allMatch(ReadingPrograms::onlyReads);
    }

    private static boolean onlyReads(ShellCommand command) {
        return command.assignedVariables().isEmpty() && runsOnlyLiteralWords(command) && !writesAFile(command)
                && (command.programAsWritten().isEmpty() || runsAReadingProgram(command));
    }

    private static boolean runsOnlyLiteralWords(ShellCommand command) {
        return command.arguments().stream().allMatch(ReadingPrograms::isLiteral);
    }

    private static boolean isLiteral(ShellWord word) {
        return !word.isSubstituted() && !word.ansiCQuoted() && !word.text().contains(ARITHMETIC) && !holdsAnOpenExpansion(word.pattern());
    }

    private static boolean holdsAnOpenExpansion(String pattern) {
        for (int at = 0; at < pattern.length(); at++) {
            char character = pattern.charAt(at);
            if (character == ESCAPE) {
                at++;
            } else if (OPEN_EXPANSIONS.indexOf(character) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean writesAFile(ShellCommand command) {
        return FileWrites.targetsOf(command).stream().anyMatch(target -> !HARMLESS_TARGETS.contains(target));
    }

    private static boolean runsAReadingProgram(ShellCommand command) {
        return Optional.ofNullable(READING_PROGRAMS.get(command.programAsWritten())).filter(readsOnly -> readsOnly.test(command)).isPresent();
    }

    private static boolean uniqWritesNoOutputFile(ShellCommand command) {
        return UNIQ_READING_OPTIONS.readIn(command.argumentTexts()).filter(given -> given.operands().size() <= 1).isPresent();
    }

    private static boolean assignsNoVariable(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.isEmpty() || !arguments.getFirst().startsWith(VARIABLE_ASSIGNMENT);
    }

    private static boolean asksOnlyAboutFilesAndValues(ShellCommand command) {
        return command.argumentTexts().stream().filter(ReadingPrograms::isAnOperator).allMatch(TEST_OPERATORS::contains);
    }

    private static boolean isAnOperator(String argument) {
        return argument.startsWith(OPTION) && argument.length() > OPTION.length();
    }

    private static boolean runsOnlyACommandString(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.size() >= 2 && arguments.getFirst().equals(COMMAND_STRING) && !isAnOption(arguments.get(1))
                && PlainScripts.keepToAPlainGrammar(arguments.get(1));
    }

    private static boolean isAnOption(String argument) {
        return argument.startsWith("-") || argument.startsWith("+");
    }

    private static boolean reportsTheReview(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.size() >= REVIEW_REPORT.size() && arguments.subList(0, REVIEW_REPORT.size()).equals(REVIEW_REPORT);
    }
}
