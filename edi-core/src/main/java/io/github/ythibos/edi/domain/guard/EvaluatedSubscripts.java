package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Set;

final class EvaluatedSubscripts {

    private static final Set<String> EVALUATING_BUILTINS = Set.of("test", "[", "[[", "let", "unset", "export", "declare", "typeset", "local", "readonly",
            "read", "mapfile", "readarray");
    private static final String PRINTF = "printf";
    private static final String INTO_A_VARIABLE = "-v";
    private static final List<String> SUBSTITUTIONS = List.of("$(", "`");

    private EvaluatedSubscripts() {
    }

    static List<ShellCommand> commandsRunBy(ShellCommand command, int nesting) {
        return evaluatesItsArguments(command)
                ? command.argumentTexts().stream().filter(EvaluatedSubscripts::substitutesInASubscript)
                        .flatMap(argument -> ShellParser.substitutionsIn(argument, nesting + 1).stream()).toList()
                : List.of();
    }

    private static boolean substitutesInASubscript(String argument) {
        int subscript = argument.indexOf('[');
        return subscript >= 0 && SUBSTITUTIONS.stream().anyMatch(opening -> argument.indexOf(opening, subscript) >= 0);
    }

    private static boolean evaluatesItsArguments(ShellCommand command) {
        return EVALUATING_BUILTINS.contains(command.program())
                || command.runs(PRINTF) && command.argumentTexts().stream().limit(1).anyMatch(argument -> argument.startsWith(INTO_A_VARIABLE));
    }
}
