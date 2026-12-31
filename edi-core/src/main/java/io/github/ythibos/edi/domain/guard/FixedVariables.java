package io.github.ythibos.edi.domain.guard;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

final class FixedVariables {

    private static final FixedVariables NONE = new FixedVariables(Map.of());
    private static final Set<String> PROGRAMS_THAT_LEAVE_VARIABLES_ALONE = Set.of("mkdir", "touch", "truncate", "cp", "mv", "rm", "rmdir", "ln", "cat",
            "echo", "printf", "tee", "ls", "sed", "perl", "grep", "git", "chmod", "install", "rsync", "tar", "head", "tail", "wc", "sort", "find", "dd",
            "diff", "stat", "realpath", "dirname", "basename", "cd", "pwd", "test", "[", "true", "false", "mvn", "mvnw", "npm", "node", "java", "make");
    private static final Set<String> NAMES_THE_SHELL_SETS = Set.of("pwd", "oldpwd", "ifs", "random", "seconds", "lineno", "_", "reply", "optarg",
            "optind", "mapfile", "match", "mbegin", "mend", "cdpath", "path", "fpath", "manpath", "mailpath", "module_path", "prompt", "ps1", "prompt2",
            "ps2", "prompt3", "ps3", "prompt4", "ps4", "rprompt", "rps1", "rprompt2", "rps2", "fignore", "psvar");
    private static final Set<String> PREFIXES_THE_SHELL_SETS = Set.of("bash", "zsh", "lc_", "hist");
    private static final Set<String> SPLITTING_VARIABLE = Set.of("IFS");
    private static final String OPTION = "-";
    private static final String EXPANSION = "$";
    private static final String HOME_DIRECTORY = "~";

    private final Map<String, String> values;

    private FixedVariables(Map<String, String> values) {
        this.values = values;
    }

    static FixedVariables in(ShellScript.Parsed script) {
        if (script.expandsInAHereDocument() || !script.commands().stream().allMatch(FixedVariables::isPlain)) {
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
        return runsAProgramThatLeavesVariablesAlone(command) && command.assignments().stream().allMatch(ShellWord::isLiteral)
                && command.arguments().stream().allMatch(ShellWord::readsOnlyVariables) && !mayPrintIntoAVariable(command)
                && VariableChanges.madeBy(command, SPLITTING_VARIABLE).isEmpty();
    }

    private static boolean runsAProgramThatLeavesVariablesAlone(ShellCommand command) {
        return command.programAsWritten().isEmpty()
                || command.programWord().isLiteral() && PROGRAMS_THAT_LEAVE_VARIABLES_ALONE.contains(command.program());
    }

    private static boolean mayPrintIntoAVariable(ShellCommand command) {
        return command.runs("printf") && command.argumentTexts().stream().findFirst().filter(FixedVariables::mayBeAnOption).isPresent();
    }

    private static boolean mayBeAnOption(String argument) {
        return argument.startsWith(OPTION) || argument.startsWith(EXPANSION);
    }

    private static Map<String, String> assignedBy(List<ShellWord> leadingAssignments) {
        Map<String, String> assigned = new LinkedHashMap<>();
        for (ShellWord assignment : leadingAssignments) {
            String name = CommandWrappers.assignedVariable(assignment.text()).orElseThrow();
            if (isAPlainLiteralAssignment(assignment, name)) {
                assigned.put(name, assignment.text().substring(name.length() + 1));
            } else {
                assigned.remove(name);
            }
        }
        return assigned;
    }

    private static boolean isAPlainLiteralAssignment(ShellWord assignment, String name) {
        String value = assignment.text().substring(Math.min(assignment.text().length(), name.length() + 1));
        return assignment.isLiteral() && assignment.text().startsWith(name + "=") && assignment.text().equals(assignment.pattern())
                && !value.isEmpty() && value.chars().noneMatch(Character::isWhitespace) && !value.startsWith(HOME_DIRECTORY);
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

    private static boolean isSetByTheShell(String name) {
        String lowered = name.toLowerCase(Locale.ROOT);
        return NAMES_THE_SHELL_SETS.contains(lowered) || PREFIXES_THE_SHELL_SETS.stream().anyMatch(lowered::startsWith);
    }
}
