package io.github.ythibos.edi.domain.guard;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class FixedVariables {

    private final Map<String, String> values;
    private final Map<String, Integer> firstAssignedAt;

    private FixedVariables(Map<String, String> values, Map<String, Integer> firstAssignedAt) {
        this.values = values;
        this.firstAssignedAt = firstAssignedAt;
    }

    static FixedVariables in(List<ShellCommand> commands) {
        Map<String, Set<String>> literalValues = new HashMap<>();
        Map<String, Integer> firstAssignedAt = new HashMap<>();
        Set<String> unsettled = new HashSet<>();
        for (int index = 0; index < commands.size(); index++) {
            if (commands.get(index).onlyAssigns()) {
                recordAssignments(commands.get(index), index, literalValues, firstAssignedAt, unsettled);
            }
        }
        Set<String> candidates = new TreeSet<>(firstAssignedAt.keySet());
        commands.stream().filter(command -> !command.onlyAssigns()).forEach(command -> unsettled.addAll(changedByOtherMeans(command, candidates)));
        return new FixedVariables(singleValues(literalValues, unsettled), firstAssignedAt);
    }

    Map<String, String> before(int index) {
        Map<String, String> known = new HashMap<>(values);
        known.keySet().removeIf(name -> firstAssignedAt.get(name) >= index);
        return known;
    }

    private static void recordAssignments(ShellCommand command, int index, Map<String, Set<String>> literalValues,
            Map<String, Integer> firstAssignedAt, Set<String> unsettled) {
        for (ShellWord assignment : command.assignments()) {
            String name = CommandWrappers.assignedVariable(assignment.text()).orElseThrow();
            firstAssignedAt.putIfAbsent(name, index);
            if (isAPlainLiteralAssignment(assignment, name)) {
                literalValues.computeIfAbsent(name, _ -> new HashSet<>()).add(assignment.text().substring(name.length() + 1));
            } else {
                unsettled.add(name);
            }
        }
    }

    private static boolean isAPlainLiteralAssignment(ShellWord assignment, String name) {
        return assignment.isLiteral() && assignment.text().startsWith(name + "=") && assignment.text().equals(assignment.pattern());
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

    private static Map<String, String> singleValues(Map<String, Set<String>> literalValues, Set<String> unsettled) {
        Map<String, String> values = new HashMap<>();
        literalValues.forEach((name, given) -> {
            if (given.size() == 1 && !unsettled.contains(name)) {
                values.put(name, given.iterator().next());
            }
        });
        return values;
    }
}
