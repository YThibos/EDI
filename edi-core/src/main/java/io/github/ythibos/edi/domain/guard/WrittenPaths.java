package io.github.ythibos.edi.domain.guard;

import java.util.List;

public final class WrittenPaths {

    private static final String WORKING_DIRECTORY = "$PWD";
    private static final String WORKING_DIRECTORY_IN_BRACES = "${PWD}";
    private static final String CURRENT_DIRECTORY = ".";

    private WrittenPaths() {
    }

    public static List<String> writtenBy(String script) {
        try {
            return targetsOf(ShellScript.commandsIn(script), ShellScript.leadingAssignmentsIn(script)).stream()
                    .map(WrittenPaths::withTheWorkingDirectoryRead).toList();
        } catch (UnreadableCommand unreadable) {
            return List.of();
        }
    }

    private static List<String> targetsOf(List<ShellCommand> commands, int leadingAssignments) {
        FixedVariables fixed = FixedVariables.in(commands, leadingAssignments);
        return commands.stream().map(fixed::read).flatMap(command -> FileWrites.targetsOf(command).stream()).toList();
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
