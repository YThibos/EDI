package io.github.ythibos.edi.domain.guard;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

final class VariableChanges {

    private static final Set<String> DECLARATIONS = Set.of("export", "declare", "typeset", "local", "readonly", "read", "mapfile", "readarray");
    private static final Set<String> FRESH_ENVIRONMENTS = Set.of("systemd-run");
    private static final Set<String> EVERY_VARIABLE = Set.of("every variable");
    private static final String INTO_A_VARIABLE = "-v";

    private final Set<String> watched;

    private VariableChanges(Set<String> watched) {
        this.watched = watched;
    }

    static Set<String> madeBy(ShellCommand command, Set<String> watched) {
        return new VariableChanges(watched).madeBy(command);
    }

    private Set<String> madeBy(ShellCommand command) {
        Set<String> changed = new TreeSet<>(watchedAmong(command.assignedVariables()));
        changed.addAll(watchedAmong(List.of(command.programAsWritten())));
        changed.addAll(switch (command.program()) {
            case "unset" -> named(command);
            case "env" -> changedByEnv(command);
            case "exec" -> clearedByExec(command.argumentTexts());
            case "let" -> assignedByLet(command.argumentTexts());
            case "printf" -> writtenByPrintf(command.argumentTexts());
            default -> otherwiseChanged(command);
        });
        return changed;
    }

    private Set<String> watchedAmong(Collection<String> names) {
        Set<String> found = new TreeSet<>(names);
        found.retainAll(watched);
        return found;
    }

    private Set<String> named(ShellCommand command) {
        try {
            return watchedAmong(command.arguments().stream().filter(word -> !word.redirectionTarget()).flatMap(VariableChanges::namesIn).toList());
        } catch (UntraceablePaths unknownNames) {
            return EVERY_VARIABLE;
        }
    }

    private static Stream<String> namesIn(ShellWord word) {
        return CommandWrappers.assignedVariable(word.text()).map(Stream::of)
                .orElseGet(() -> word.spreadByItsBraces().stream().map(ShellWord::text)
                        .map(name -> CommandWrappers.assignedVariable(name).orElse(name)));
    }

    private Set<String> changedByEnv(ShellCommand command) {
        EnvOptions options = EnvOptions.read(command.arguments(), 0);
        boolean namesThemFromInput = command.argumentsFromInput() && (options.unsetsAVariable() || !options.reachesItsCommand());
        return options.clearsEveryVariable() || namesThemFromInput ? EVERY_VARIABLE : watchedAmong(options.changedVariables());
    }

    private static Set<String> clearedByExec(List<String> arguments) {
        for (String argument : arguments) {
            if (!argument.startsWith("-") || argument.equals("--")) {
                return Set.of();
            }
            if (argument.indexOf('c') > 0) {
                return EVERY_VARIABLE;
            }
        }
        return Set.of();
    }

    private Set<String> assignedByLet(List<String> expressions) {
        return watchedAmong(expressions.stream().flatMap(expression -> ArithmeticAssignments.namesIn(expression).stream()).toList());
    }

    private Set<String> writtenByPrintf(List<String> arguments) {
        if (arguments.isEmpty() || !arguments.getFirst().startsWith(INTO_A_VARIABLE)) {
            return Set.of();
        }
        String joined = arguments.getFirst().substring(INTO_A_VARIABLE.length());
        return watchedAmong(joined.isEmpty() ? arguments.stream().skip(1).limit(1).toList() : List.of(joined));
    }

    private Set<String> otherwiseChanged(ShellCommand command) {
        if (FRESH_ENVIRONMENTS.contains(command.program())) {
            return EVERY_VARIABLE;
        }
        return DECLARATIONS.contains(command.program()) ? named(command) : Set.of();
    }
}
