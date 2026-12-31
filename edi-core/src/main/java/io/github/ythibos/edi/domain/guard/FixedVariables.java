package io.github.ythibos.edi.domain.guard;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class FixedVariables {

    private static final FixedVariables NONE = new FixedVariables(Map.of());
    private static final Set<String> PROGRAMS_THAT_LEAVE_VARIABLES_ALONE = Set.of("mkdir", "touch", "truncate", "cp", "mv", "rm", "rmdir", "ln", "cat",
            "echo", "tee", "ls", "sed", "perl", "grep", "git", "chmod", "install", "rsync", "tar", "head", "tail", "wc", "sort", "find", "dd", "diff",
            "stat", "realpath", "dirname", "basename", "cd", "pwd", "true", "false", "test", "[", "mvn", "mvnw", "npm", "node", "java", "make");
    private static final Set<String> NAMES_THE_SHELL_SETS = Set.of("cdpath", "mailpath", "seconds", "lines", "path", "random", "manpath", "username",
            "parameters", "optind", "nullcmd", "readnullcmd", "ifs", "optarg", "prompt", "prompt2", "prompt3", "prompt4", "ps1", "ps2", "ps3", "ps4",
            "rprompt", "rprompt2", "rps1", "rps2", "sprompt", "funcnest", "uid", "euid", "gid", "egid", "ppid", "fignore", "term", "home", "fpath",
            "module_path", "ttyidle", "lineno", "savehist", "_", "psvar", "shlvl", "lang", "argv", "argc", "status", "pipestatus", "wordchars", "watch",
            "columns", "keyboard_hack", "try_block_error", "try_block_interrupt", "reply", "mapfile", "match", "mbegin", "mend", "pwd", "oldpwd",
            "dirstack", "funcname", "shellopts", "groups", "hostname", "hosttype", "machtype", "opterr", "ostype", "srandom", "epochrealtime", "epochseconds", "comp_wordbreaks");
    private static final Set<String> PREFIXES_THE_SHELL_SETS = Set.of("bash", "zsh", "lc_", "hist");
    private static final Pattern EVALUATED_SYNTAX = Pattern.compile("[$`\\[(=]|\\+\\+|--");
    private static final Set<String> TESTS = Set.of("test", "[");
    private static final String BRACKET = "[";
    private static final String BRACKET_END = "]";
    private static final Set<String> FILE_TESTS = Set.of("-b", "-c", "-d", "-e", "-f", "-g", "-h", "-k", "-p", "-r", "-s", "-u", "-w", "-x", "-L", "-O",
            "-G", "-S", "-N", "-n", "-z");
    private static final Set<String> SPLITTING_VARIABLE = Set.of("IFS");
    private static final Pattern PLAIN_ASSIGNMENT = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*=[A-Za-z0-9_./+,:@%-]+");

    private final Map<String, String> values;

    private FixedVariables(Map<String, String> values) {
        this.values = values;
    }

    static FixedVariables in(ShellScript.Parsed script) {
        if (script.expandsInAHereDocument() || !script.commands().stream().allMatch(FixedVariables::isPlain) || !testsOnlyFiles(script.commands())) {
            return NONE;
        }
        Map<String, String> assigned = assignedBy(script.leadingAssignments());
        assigned.keySet().removeAll(changedBy(commandsAfterTheLeadingAssignments(script), assigned.keySet()));
        assigned.keySet().removeIf(FixedVariables::isSetByTheShell);
        return new FixedVariables(assigned);
    }

    ShellCommand read(ShellCommand command) {
        return command.isReparsed() ? command : command.readingVariables(values);
    }

    private static boolean isPlain(ShellCommand command) {
        return runsAProgramThatLeavesVariablesAlone(command) && command.assignments().stream().allMatch(FixedVariables::isAssignedSafely)
                && command.arguments().stream().allMatch(ShellWord::readsOnlyVariables)
                && VariableChanges.madeBy(command, SPLITTING_VARIABLE).isEmpty();
    }

    private static boolean runsAProgramThatLeavesVariablesAlone(ShellCommand command) {
        return command.programAsWritten().isEmpty() || PROGRAMS_THAT_LEAVE_VARIABLES_ALONE.contains(command.programAsWritten())
                || command.programWord().isLiteral() && PROGRAMS_THAT_LEAVE_VARIABLES_ALONE.contains(command.program());
    }

    private static boolean isAssignedSafely(ShellWord assignment) {
        String name = CommandWrappers.assignedVariable(assignment.text()).orElseThrow();
        return assignment.isLiteral() && !EVALUATED_SYNTAX.matcher(valueOf(assignment)).find() && (!isSetByTheShell(name) || isAPlainAssignment(assignment));
    }

    private static String valueOf(ShellWord assignment) {
        return assignment.text().substring(assignment.text().indexOf('=') + 1);
    }

    private static boolean isSetByTheShell(String name) {
        String lowered = name.toLowerCase(Locale.ROOT);
        return NAMES_THE_SHELL_SETS.contains(lowered) || PREFIXES_THE_SHELL_SETS.stream().anyMatch(lowered::startsWith);
    }

    private static boolean isAPlainAssignment(ShellWord assignment) {
        return PLAIN_ASSIGNMENT.matcher(assignment.text()).matches() && assignment.text().equals(assignment.pattern());
    }

    private static boolean testsOnlyFiles(List<ShellCommand> commands) {
        List<ShellCommand> tests = commands.stream().filter(FixedVariables::isATest).toList();
        return tests.isEmpty() || tests.stream().allMatch(FixedVariables::testsOneFile) && commands.stream().allMatch(FixedVariables::assignsNothingWithABlank);
    }

    private static boolean isATest(ShellCommand command) {
        return TESTS.contains(command.programAsWritten());
    }

    private static boolean testsOneFile(ShellCommand test) {
        List<ShellWord> words = test.arguments();
        boolean bracketed = test.programAsWritten().equals(BRACKET);
        int expected = bracketed ? 3 : 2;
        return words.size() == expected && words.getFirst().isLiteral() && FILE_TESTS.contains(words.getFirst().text())
                && (!bracketed || words.getLast().isLiteral() && words.getLast().text().equals(BRACKET_END));
    }

    private static boolean assignsNothingWithABlank(ShellCommand command) {
        return command.assignments().stream().noneMatch(assignment -> valueOf(assignment).chars().anyMatch(Character::isWhitespace));
    }

    private static Map<String, String> assignedBy(List<ShellWord> leadingAssignments) {
        Map<String, String> assigned = new LinkedHashMap<>();
        for (ShellWord assignment : leadingAssignments) {
            String name = CommandWrappers.assignedVariable(assignment.text()).orElseThrow();
            if (isAPlainAssignment(assignment)) {
                assigned.put(name, assignment.text().substring(name.length() + 1));
            } else {
                assigned.remove(name);
            }
        }
        return assigned;
    }

    private static List<ShellCommand> commandsAfterTheLeadingAssignments(ShellScript.Parsed script) {
        Set<ShellWord> leading = Collections.newSetFromMap(new IdentityHashMap<>());
        leading.addAll(script.leadingAssignments());
        return script.commands().stream().filter(command -> !(command.onlyAssigns() && leading.containsAll(command.assignments()))).toList();
    }

    private static Set<String> changedBy(List<ShellCommand> commands, Set<String> candidates) {
        Set<String> watched = Set.copyOf(candidates);
        return commands.stream().flatMap(command -> VariableChanges.madeBy(command, watched).stream()).collect(Collectors.toCollection(HashSet::new));
    }
}
