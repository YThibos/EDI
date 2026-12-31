package io.github.ythibos.edi.domain.guard;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class FixedVariables {

    private static final FixedVariables NONE = new FixedVariables(Map.of());
    private static final Set<String> KEPT_BY_THE_SHELL = Set.of("pwd", "oldpwd", "ifs", "random", "seconds", "lineno", "_", "reply", "optarg", "optind",
            "mapfile", "bash_rematch", "match", "mbegin", "mend", "cdpath", "path", "fpath", "manpath", "mailpath", "module_path");
    private static final Set<String> CHANGING_VARIABLES = Set.of(".", "source", "eval", "exec", "read", "readarray", "mapfile", "getopts", "declare",
            "typeset", "local", "export", "readonly", "unset", "let", "integer", "float", "vared", "trap", "wait");
    private static final Pattern ARRAY_OPTION = Pattern.compile("[-+][a-zA-Z]*A[a-zA-Z]*");
    private static final Pattern ASSIGNING_EXPANSION = Pattern.compile("\\$\\{[^}]*=");
    private static final Set<String> SPLITTING_VARIABLE = Set.of("IFS");
    private static final String INTO_A_VARIABLE = "-v";
    private static final String HOME_DIRECTORY = "~";

    private final Map<String, String> values;

    private FixedVariables(Map<String, String> values) {
        this.values = values;
    }

    static FixedVariables in(ShellScript.Parsed script) {
        if (script.commands().stream().anyMatch(FixedVariables::changesVariablesInAWayItCannotRead)) {
            return NONE;
        }
        Set<ShellWord> leading = Collections.newSetFromMap(new IdentityHashMap<>());
        leading.addAll(script.leadingAssignments());
        Map<String, String> assigned = assignedBy(script.leadingAssignments());
        assigned.keySet().removeAll(changedBy(commandsAfter(script, leading), assigned.keySet()));
        assigned.keySet().removeIf(name -> KEPT_BY_THE_SHELL.contains(name.toLowerCase(Locale.ROOT)));
        return new FixedVariables(assigned);
    }

    ShellCommand read(ShellCommand command) {
        return command.isReparsed() ? command : command.readingVariables(values);
    }

    private static boolean changesVariablesInAWayItCannotRead(ShellCommand command) {
        return CHANGING_VARIABLES.contains(command.program()) || printsIntoAVariable(command) || setsAnArray(command)
                || !VariableChanges.madeBy(command, SPLITTING_VARIABLE).isEmpty() || command.argumentTexts().stream().anyMatch(FixedVariables::assignsInAnExpansion);
    }

    private static boolean printsIntoAVariable(ShellCommand command) {
        return command.runs("printf") && command.argumentTexts().stream().anyMatch(argument -> argument.startsWith(INTO_A_VARIABLE));
    }

    private static boolean setsAnArray(ShellCommand command) {
        return command.runs("set") && command.argumentTexts().stream().anyMatch(argument -> ARRAY_OPTION.matcher(argument).matches());
    }

    private static boolean assignsInAnExpansion(String word) {
        return ASSIGNING_EXPANSION.matcher(word).find();
    }

    private static List<ShellCommand> commandsAfter(ShellScript.Parsed script, Set<ShellWord> leading) {
        return script.commands().stream().filter(command -> !isALeadingAssignment(command, leading)).toList();
    }

    private static boolean isALeadingAssignment(ShellCommand command, Set<ShellWord> leading) {
        return command.onlyAssigns() && leading.containsAll(command.assignments());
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

    private static Set<String> changedBy(List<ShellCommand> commands, Set<String> candidates) {
        Set<String> watched = new TreeSet<>(candidates);
        Set<String> changed = new HashSet<>();
        commands.forEach(command -> changed.addAll(changedByOtherMeans(command, watched)));
        return changed;
    }

    private static Set<String> changedByOtherMeans(ShellCommand command, Set<String> candidates) {
        Set<String> changed = new HashSet<>(VariableChanges.madeBy(command, candidates));
        if (!candidates.containsAll(changed)) {
            return candidates;
        }
        candidates.stream().filter(name -> namedOrAssignedByAWordOf(command, name)).forEach(changed::add);
        return changed;
    }

    private static boolean namedOrAssignedByAWordOf(ShellCommand command, String name) {
        Pattern assigned = Pattern.compile("(?<!\\w)" + Pattern.quote(name) + "(\\[[^\\]]*\\])?\\s*(:?=|[-+*/%&|^]=|<<=|>>=)");
        return Stream.concat(Stream.of(command.programAsWritten()), command.argumentTexts().stream())
                .anyMatch(word -> word.equals(name) || assigned.matcher(word).find());
    }
}
