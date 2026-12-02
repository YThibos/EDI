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
    private static final String RIPGREP_PREPROCESSOR = "--pre";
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
            Map.entry("rg", command -> command.argumentTexts().stream().map(ReadingPrograms::optionNameOf).noneMatch(RIPGREP_PREPROCESSOR::equals)),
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
            Map.entry("test", WHATEVER_IT_IS_GIVEN),
            Map.entry("[", WHATEVER_IT_IS_GIVEN),
            Map.entry("sh", ReadingPrograms::runsOnlyACommandString),
            Map.entry("bash", ReadingPrograms::runsOnlyACommandString),
            Map.entry("edi", ReadingPrograms::reportsTheReview));
    private static final GuardRefusal REFUSED = new GuardRefusal(Rule.REVIEWER_READS_ONLY, "a write by a reviewer",
            "a reviewer only reads: its shell runs only reading programs, it writes no file, changes no repository and no forge, builds nothing"
                    + " and fixes nothing it judges; it reports its findings with edi review report.");
    private static final String OPEN_EXPANSIONS = "$*?[{(";
    private static final String ARITHMETIC = "$((";
    private static final String LINE_CONTINUATION = "\\\n";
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
        return keepsToAPlainGrammar(script) && ShellScript.commandsIn(script).stream().allMatch(ReadingPrograms::onlyReads);
    }

    private static boolean keepsToAPlainGrammar(String script) {
        return !script.contains(LINE_CONTINUATION) && ShellParser.hereDocumentsIn(script).arePlain();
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

    private static String optionNameOf(String argument) {
        int joined = argument.indexOf('=');
        return joined < 0 ? argument : argument.substring(0, joined);
    }

    private static boolean uniqWritesNoOutputFile(ShellCommand command) {
        return UNIQ_READING_OPTIONS.readIn(command.argumentTexts()).filter(given -> given.operands().size() <= 1).isPresent();
    }

    private static boolean assignsNoVariable(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.isEmpty() || !arguments.getFirst().startsWith(VARIABLE_ASSIGNMENT);
    }

    private static boolean runsOnlyACommandString(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.size() >= 2 && arguments.getFirst().equals(COMMAND_STRING) && !isAnOption(arguments.get(1))
                && keepsToAPlainGrammar(arguments.get(1));
    }

    private static boolean isAnOption(String argument) {
        return argument.startsWith("-") || argument.startsWith("+");
    }

    private static boolean reportsTheReview(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.size() >= REVIEW_REPORT.size() && arguments.subList(0, REVIEW_REPORT.size()).equals(REVIEW_REPORT);
    }
}
