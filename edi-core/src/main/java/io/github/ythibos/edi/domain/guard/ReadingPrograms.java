package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.rule.Rule;

public final class ReadingPrograms {

    private static final Predicate<ShellCommand> WHATEVER_IT_IS_GIVEN = _ -> true;
    private static final Set<String> HARMLESS_TARGETS = Set.of("/dev/null", "/dev/stdout", "/dev/stderr");
    private static final String OPTIONS_END = "--";
    private static final String LONG_OPTION = "--";
    private static final Set<String> FIND_WRITES_OR_RUNS = Set.of("-delete", "-fprint", "-fprint0", "-fprintf", "-fls", "-exec", "-execdir", "-ok",
            "-okdir");
    private static final Pattern AWK_WRITES_OR_RUNS = Pattern.compile("\\bprintf?\\b[^;{}\\n]*[>|]|\\bsystem\\s*\\(|\\|\\s*(getline\\b|&)");
    private static final Set<String> AWK_OPTIONS_WITH_VALUES = Set.of("-F", "-v");
    private static final String AWK_PROGRAM_FILE = "-f";
    private static final String AWK_LONG_PROGRAM_FILE = "--file";
    private static final String SORT_OUTPUT = "--output";
    private static final char SORT_OUTPUT_LETTER = 'o';
    private static final Set<String> UNIQ_OPTIONS_WITH_VALUES = Set.of("-f", "-s", "-w");
    private static final String RIPGREP_PREPROCESSOR = "--pre";
    private static final Set<String> MAGIC_COMPILATIONS = Set.of("-C", "--compile");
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
            Map.entry("sort", ReadingPrograms::sortsToItsOutput),
            Map.entry("uniq", command -> operandsOf(command.argumentTexts(), UNIQ_OPTIONS_WITH_VALUES).size() <= 1),
            Map.entry("cut", WHATEVER_IT_IS_GIVEN),
            Map.entry("tr", WHATEVER_IT_IS_GIVEN),
            Map.entry("diff", WHATEVER_IT_IS_GIVEN),
            Map.entry("sed", ReadingPrograms::sedReadsOnly),
            Map.entry("awk", ReadingPrograms::awkReadsOnly),
            Map.entry("jq", WHATEVER_IT_IS_GIVEN),
            Map.entry("stat", WHATEVER_IT_IS_GIVEN),
            Map.entry("file", command -> command.argumentTexts().stream().noneMatch(MAGIC_COMPILATIONS::contains)),
            Map.entry("echo", WHATEVER_IT_IS_GIVEN),
            Map.entry("printf", WHATEVER_IT_IS_GIVEN),
            Map.entry("cd", WHATEVER_IT_IS_GIVEN),
            Map.entry("pwd", WHATEVER_IT_IS_GIVEN),
            Map.entry("test", WHATEVER_IT_IS_GIVEN),
            Map.entry("[", WHATEVER_IT_IS_GIVEN),
            Map.entry("edi", ReadingPrograms::reportsTheReview));
    private static final GuardRefusal REFUSED = new GuardRefusal(Rule.REVIEWER_READS_ONLY, "a write by a reviewer",
            "a reviewer only reads: its shell runs only reading programs, it writes no file, changes no repository and no forge, builds nothing"
                    + " and fixes nothing it judges; it reports its findings with edi review report.");

    private ReadingPrograms() {
    }

    public static Optional<GuardRefusal> refusalForWriting() {
        return Optional.of(REFUSED);
    }

    public static Optional<GuardRefusal> refusalFor(String script) {
        try {
            return ShellScript.commandsIn(script).stream().allMatch(ReadingPrograms::onlyReads) ? Optional.empty() : refusalForWriting();
        } catch (UnreadableCommand unreadable) {
            return refusalForWriting();
        }
    }

    private static boolean onlyReads(ShellCommand command) {
        return command.assignedVariables().isEmpty() && !writesAFile(command) && (command.programAsWritten().isEmpty() || runsAReadingProgram(command));
    }

    private static boolean writesAFile(ShellCommand command) {
        return FileWrites.targetsOf(command).stream().anyMatch(target -> !HARMLESS_TARGETS.contains(target));
    }

    private static boolean runsAReadingProgram(ShellCommand command) {
        if (CommandWrappers.SHELLS.contains(command.programAsWritten())) {
            return !ShellInvocation.runsAScriptFile(command.arguments());
        }
        return Optional.ofNullable(READING_PROGRAMS.get(command.programAsWritten())).filter(readsOnly -> readsOnly.test(command)).isPresent();
    }

    private static String optionNameOf(String argument) {
        int joined = argument.indexOf('=');
        return joined < 0 ? argument : argument.substring(0, joined);
    }

    private static boolean sortsToItsOutput(ShellCommand command) {
        return command.argumentTexts().stream().noneMatch(argument -> argument.startsWith(SORT_OUTPUT)
                || isAShortOptionCluster(argument) && argument.indexOf(SORT_OUTPUT_LETTER) > 0);
    }

    private static boolean isAShortOptionCluster(String argument) {
        return argument.startsWith("-") && !argument.startsWith(LONG_OPTION);
    }

    private static List<String> operandsOf(List<String> arguments, Set<String> optionsWithValues) {
        List<String> operands = new ArrayList<>();
        int index = 0;
        while (index < arguments.size()) {
            String argument = arguments.get(index);
            if (argument.equals(OPTIONS_END)) {
                operands.addAll(arguments.subList(index + 1, arguments.size()));
                return operands;
            }
            if (isAnOption(argument)) {
                index += optionsWithValues.contains(argument) ? 2 : 1;
            } else {
                operands.add(argument);
                index++;
            }
        }
        return operands;
    }

    private static boolean isAnOption(String argument) {
        return argument.length() > 1 && argument.startsWith("-");
    }

    private static boolean sedReadsOnly(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return InPlaceEditor.named(command.program()).filter(editor -> editor.editsInPlace(arguments)).isEmpty()
                && !SedProgram.writesOrRuns(arguments);
    }

    private static boolean awkReadsOnly(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.stream().noneMatch(ReadingPrograms::namesAnAwkProgramFile)
                && operandsOf(arguments, AWK_OPTIONS_WITH_VALUES).stream().findFirst().filter(program -> !AWK_WRITES_OR_RUNS.matcher(program).find())
                .isPresent();
    }

    private static boolean namesAnAwkProgramFile(String argument) {
        return argument.startsWith(AWK_PROGRAM_FILE) || argument.startsWith(AWK_LONG_PROGRAM_FILE);
    }

    private static boolean reportsTheReview(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        return arguments.size() >= REVIEW_REPORT.size() && arguments.subList(0, REVIEW_REPORT.size()).equals(REVIEW_REPORT);
    }
}
