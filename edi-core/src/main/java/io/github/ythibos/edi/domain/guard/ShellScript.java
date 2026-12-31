package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.stream.Stream;

public final class ShellScript {

    private ShellScript() {
    }

    public static List<ShellCommand> commandsIn(String script) {
        return commandsIn(script, 0);
    }

    static int leadingAssignmentsIn(String script) {
        return ShellParser.leadingAssignmentsIn(script);
    }

    static List<ShellCommand> commandsIn(String script, int nesting) {
        return commandsOf(ShellParser.simpleCommandsIn(script, nesting), nesting);
    }

    static List<ShellCommand> commandsOf(List<List<ShellWord>> simpleCommands, int nesting) {
        return simpleCommands.stream()
                .flatMap(words -> CommandWrappers.unwrapped(words, nesting).stream())
                .flatMap(ShellScript::withSubstitutions)
                .toList();
    }

    private static Stream<ShellCommand> withSubstitutions(ShellCommand command) {
        return Stream.concat(Stream.of(command), command.arguments().stream().flatMap(word -> word.substitutions().stream()));
    }
}
