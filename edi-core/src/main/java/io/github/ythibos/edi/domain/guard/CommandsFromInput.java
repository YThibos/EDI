package io.github.ythibos.edi.domain.guard;

import java.util.Set;

final class CommandsFromInput {

    private static final String XARGS = "xargs";
    private static final Set<String> REPLACING_OPTIONS = Set.of("I", "i", "replace");
    private static final String USUAL_MARK = "{}";

    private CommandsFromInput() {
    }

    static boolean nameTheProgramOf(ShellCommand command) {
        return command.argumentsFromInput() && CommandWrappers.runsAnotherCommand(command.program())
                || command.programAsWritten().contains(USUAL_MARK)
                || command.runs(XARGS) && replacesAMarkInItsProgram(CommandWrappers.XARGS.read(command.arguments()));
    }

    private static boolean replacesAMarkInItsProgram(OptionGrammar.Reading xargs) {
        return !xargs.rest().isEmpty() && xargs.options().stream()
                .filter(option -> REPLACING_OPTIONS.contains(option.name()))
                .map(option -> option.value().isEmpty() ? USUAL_MARK : option.value())
                .anyMatch(xargs.rest().getFirst().text()::contains);
    }
}
