package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.stream.Stream;

public final class ShellScript {

    private ShellScript() {
    }

    public static List<ShellCommand> commandsIn(String script) {
        return commandsIn(script, 0);
    }

    static Parsed parsed(String script) {
        ShellParser.Parsed simple = ShellParser.parsedIn(script, 0);
        return new Parsed(commandsOf(simple.commands(), 0), simple.leadingAssignments(), simple.expandsInAHereDocument());
    }

    record Parsed(List<ShellCommand> commands, List<ShellWord> leadingAssignments, boolean expandsInAHereDocument) {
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
