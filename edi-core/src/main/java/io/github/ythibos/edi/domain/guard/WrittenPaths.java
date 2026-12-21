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
            return ShellScript.commandsIn(script).stream().flatMap(command -> FileWrites.targetsOf(command).stream())
                    .map(WrittenPaths::withTheWorkingDirectoryRead).toList();
        } catch (UnreadableCommand unreadable) {
            return List.of();
        }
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
