package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.stream.IntStream;

public final class WrittenPaths {

    private static final String WORKING_DIRECTORY = "$PWD";
    private static final String WORKING_DIRECTORY_IN_BRACES = "${PWD}";
    private static final String CURRENT_DIRECTORY = ".";

    private WrittenPaths() {
    }

    public static List<String> writtenBy(String script) {
        try {
            return targetsOf(ShellScript.commandsIn(script)).stream().map(WrittenPaths::withTheWorkingDirectoryRead).toList();
        } catch (UnreadableCommand unreadable) {
            return List.of();
        }
    }

    private static List<String> targetsOf(List<ShellCommand> commands) {
        FixedVariables fixed = FixedVariables.in(commands);
        return IntStream.range(0, commands.size())
                .mapToObj(index -> commands.get(index).readingVariables(fixed.before(index)))
                .flatMap(command -> FileWrites.targetsOf(command).stream())
                .toList();
    }

    private static String withTheWorkingDirectoryRead(String word) {
        for (String form : List.of(WORKING_DIRECTORY_IN_BRACES, WORKING_DIRECTORY)) {
            if (word.equals(form) || word.startsWith(form + "/")) {
                return CURRENT_DIRECTORY + word.substring(form.length());
            }
        }
        return word;
    }
}
