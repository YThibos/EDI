package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.stream.Stream;

public final class ShellScript {

    private ShellScript() {
    }

    public static List<ShellCommand> commandsIn(String script) {
        return commandsIn(script, 0);
    }

    static List<ShellCommand> commandsIn(String script, int nesting) {
        return commandsOf(ShellParser.simpleCommandsIn(script, nesting), nesting);
    }

    static List<ShellCommand> commandsAfterTheFirstIn(String script, int nesting) {
        List<List<ShellWord>> simpleCommands = ShellParser.simpleCommandsIn(script, nesting);
        Stream<ShellCommand> insideTheFirst = simpleCommands.stream().limit(1).flatMap(List::stream).flatMap(word -> word.substitutions().stream());
        return Stream.concat(insideTheFirst, commandsOf(simpleCommands.stream().skip(1).toList(), nesting).stream()).toList();
    }

    static List<ShellCommand> commandsOf(List<List<ShellWord>> simpleCommands, int nesting) {
        return simpleCommands.stream()
                .flatMap(words -> CommandWrappers.unwrapped(words, nesting).stream())
                .flatMap(command -> withWhatItsWordsRun(command, nesting))
                .toList();
    }

    private static Stream<ShellCommand> withWhatItsWordsRun(ShellCommand command, int nesting) {
        Stream<ShellCommand> substituted = command.arguments().stream().flatMap(word -> word.substitutions().stream());
        return Stream.of(Stream.of(command), substituted, EvaluatedSubscripts.commandsRunBy(command, nesting).stream()).flatMap(run -> run);
    }
}
