package io.github.ythibos.edi.domain.guard;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class FixedVariables {

    private static final FixedVariables NONE = new FixedVariables(Map.of());
    private static final Set<String> KEPT_BY_THE_SHELL = Set.of("PWD", "OLDPWD", "IFS", "RANDOM", "SECONDS", "LINENO", "_");
    private static final Set<String> DECLARING_PROGRAMS = Set.of("declare", "typeset", "local");
    private static final Pattern NAME_REFERENCE_OPTION = Pattern.compile("-[a-zA-Z]*n[a-zA-Z]*");
    private static final Set<String> SPLITTING_VARIABLE = Set.of("IFS");
    private static final String HOME_DIRECTORY = "~";

    private final Map<String, String> values;

    private FixedVariables(Map<String, String> values) {
        this.values = values;
    }

    static FixedVariables in(List<ShellCommand> commands, int leadingAssignments) {
        if (commands.stream().anyMatch(FixedVariables::changesHowAVariableIsRead)) {
            return NONE;
        }
        Map<String, String> assigned = assignedBy(commands.subList(0, leadingAssignments));
        Set<String> changedLater = changedBy(commands.subList(leadingAssignments, commands.size()), assigned.keySet());
        assigned.keySet().removeAll(changedLater);
        assigned.keySet().removeAll(KEPT_BY_THE_SHELL);
        return new FixedVariables(assigned);
    }

    ShellCommand read(ShellCommand command) {
        return command.isReparsed() ? command : command.readingVariables(values);
    }

    private static boolean changesHowAVariableIsRead(ShellCommand command) {
        return !VariableChanges.madeBy(command, SPLITTING_VARIABLE).isEmpty() || declaresANameReference(command);
    }

    private static boolean declaresANameReference(ShellCommand command) {
        return DECLARING_PROGRAMS.contains(command.program())
                && command.argumentTexts().stream().anyMatch(word -> NAME_REFERENCE_OPTION.matcher(word).matches());
    }

    private static Map<String, String> assignedBy(List<ShellCommand> leading) {
        Map<String, String> assigned = new LinkedHashMap<>();
        for (ShellWord assignment : leading.stream().flatMap(command -> command.assignments().stream()).toList()) {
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
