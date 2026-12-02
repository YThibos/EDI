package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Set;

final class SedProgram {

    private static final ReadingOptions READING_OPTIONS = new ReadingOptions("nErsuz", "el",
            Set.of("--quiet", "--silent", "--regexp-extended", "--separate", "--unbuffered", "--null-data", "--zero-terminated", "--posix",
                    "--debug", "--sandbox"),
            Set.of("--expression", "--line-length"));
    private static final Set<String> SCRIPT_OPTIONS = Set.of("-e", "--expression");
    private static final String WRITING_OR_RUNNING_COMMANDS = "wWe";
    private static final String WRITING_OR_RUNNING_FLAGS = "we";
    private static final String COMMANDS_TAKING_THE_LINE = "aicrR#";
    private static final String COMMANDS_TAKING_A_LABEL = "btTv:";
    private static final String BLANKS = " \t";
    private static final String LABEL_ENDS = "; \t\n";
    private static final String LINE_END = "\n";
    private static final String BETWEEN_COMMANDS = " \t\n;{}!0123456789$,~+";
    private static final String REGEX_ADDRESS_FLAGS = "IM";
    private static final char SUBSTITUTE = 's';
    private static final char TRANSLITERATE = 'y';
    private static final char ESCAPE = '\\';
    private static final char REGEX_ADDRESS = '/';

    private final String script;
    private int position;

    private SedProgram(String script) {
        this.script = script;
    }

    static boolean writesOrRuns(List<String> arguments) {
        return READING_OPTIONS.readIn(arguments).map(SedProgram::scriptsIn)
                .map(scripts -> scripts.stream().anyMatch(script -> new SedProgram(script).hasAWriteOrARun()))
                .orElse(true);
    }

    private static List<String> scriptsIn(ReadingOptions.Given given) {
        List<String> scripts = given.valuesOf(SCRIPT_OPTIONS);
        return scripts.isEmpty() ? given.operands().stream().limit(1).toList() : scripts;
    }

    private boolean hasAWriteOrARun() {
        while (aCommandFollows()) {
            char command = script.charAt(position++);
            if (WRITING_OR_RUNNING_COMMANDS.indexOf(command) >= 0 || command == SUBSTITUTE && substitutionWritesOrRuns()) {
                return true;
            }
            skipTheArgumentOf(command);
        }
        return false;
    }

    private boolean aCommandFollows() {
        while (position < script.length()) {
            char next = script.charAt(position);
            if (next == REGEX_ADDRESS || next == ESCAPE) {
                skipARegexAddress();
            } else if (BETWEEN_COMMANDS.indexOf(next) >= 0) {
                position++;
            } else {
                return true;
            }
        }
        return false;
    }

    private void skipARegexAddress() {
        if (script.charAt(position) == ESCAPE) {
            position++;
        }
        if (position < script.length()) {
            skipPast(script.charAt(position++));
        }
        while (position < script.length() && REGEX_ADDRESS_FLAGS.indexOf(script.charAt(position)) >= 0) {
            position++;
        }
    }

    private void skipPast(char delimiter) {
        while (position < script.length() && script.charAt(position) != delimiter) {
            position += script.charAt(position) == ESCAPE ? 2 : 1;
        }
        position++;
    }

    private boolean substitutionWritesOrRuns() {
        skipTwoDelimitedParts();
        while (position < script.length() && Character.isLetterOrDigit(script.charAt(position))) {
            if (WRITING_OR_RUNNING_FLAGS.indexOf(script.charAt(position++)) >= 0) {
                return true;
            }
        }
        return false;
    }

    private void skipTwoDelimitedParts() {
        if (position < script.length()) {
            char delimiter = script.charAt(position++);
            skipPast(delimiter);
            skipPast(delimiter);
        }
    }

    private void skipTheArgumentOf(char command) {
        if (command == TRANSLITERATE) {
            skipTwoDelimitedParts();
        } else if (COMMANDS_TAKING_THE_LINE.indexOf(command) >= 0) {
            skipToAnyOf(LINE_END);
        } else if (COMMANDS_TAKING_A_LABEL.indexOf(command) >= 0) {
            skipALabel();
        }
    }

    private void skipALabel() {
        while (position < script.length() && BLANKS.indexOf(script.charAt(position)) >= 0) {
            position++;
        }
        skipToAnyOf(LABEL_ENDS);
    }

    private void skipToAnyOf(String ends) {
        while (position < script.length() && ends.indexOf(script.charAt(position)) < 0) {
            position++;
        }
    }
}
