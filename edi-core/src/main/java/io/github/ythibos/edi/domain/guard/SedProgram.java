package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;

final class SedProgram {

    private static final String WRITING_OR_RUNNING_COMMANDS = "wWe";
    private static final String WRITING_OR_RUNNING_FLAGS = "we";
    private static final String COMMANDS_TAKING_THE_LINE = "aicrR#";
    private static final String COMMANDS_TAKING_A_LABEL = "btTv:";
    private static final String LABEL_ENDS = ";\n";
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
        Options options = new Options(arguments);
        return options.readsAScriptFile || options.scripts().stream().anyMatch(script -> new SedProgram(script).hasAWriteOrARun());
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
            skipToAnyOf(LABEL_ENDS);
        }
    }

    private void skipToAnyOf(String ends) {
        while (position < script.length() && ends.indexOf(script.charAt(position)) < 0) {
            position++;
        }
    }

    private static final class Options {

        private static final String OPTIONS_END = "--";
        private static final String LONG_OPTION = "--";
        private static final String SHORT_OPTION = "-";
        private static final String JOINED_VALUE = "=";
        private static final String LONG_SCRIPT = "--expression";
        private static final String LONG_SCRIPT_FILE = "--file";
        private static final String LONG_LINE_LENGTH = "--line-length";
        private static final char SCRIPT = 'e';
        private static final char SCRIPT_FILE = 'f';
        private static final char LINE_LENGTH = 'l';
        private static final char IN_PLACE = 'i';

        private final List<String> given = new ArrayList<>();
        private final List<String> operands = new ArrayList<>();
        private boolean readsAScriptFile;

        Options(List<String> arguments) {
            int index = 0;
            while (index < arguments.size()) {
                index = readAt(arguments, index);
            }
        }

        List<String> scripts() {
            return given.isEmpty() && !operands.isEmpty() ? List.of(operands.getFirst()) : given;
        }

        private int readAt(List<String> arguments, int index) {
            String argument = arguments.get(index);
            if (argument.equals(OPTIONS_END)) {
                operands.addAll(arguments.subList(index + 1, arguments.size()));
                return arguments.size();
            }
            if (argument.startsWith(LONG_OPTION)) {
                return readLongOption(arguments, index);
            }
            if (argument.startsWith(SHORT_OPTION) && argument.length() > 1) {
                return readShortOptions(arguments, index);
            }
            operands.add(argument);
            return index + 1;
        }

        private int readLongOption(List<String> arguments, int index) {
            String argument = arguments.get(index);
            int joined = argument.indexOf(JOINED_VALUE);
            String name = joined < 0 ? argument : argument.substring(0, joined);
            readsAScriptFile |= name.equals(LONG_SCRIPT_FILE);
            if (!name.equals(LONG_SCRIPT) && !name.equals(LONG_LINE_LENGTH)) {
                return index + 1;
            }
            if (name.equals(LONG_SCRIPT)) {
                given.add(joined < 0 ? valueAt(arguments, index + 1) : argument.substring(joined + 1));
            }
            return joined < 0 ? index + 2 : index + 1;
        }

        private int readShortOptions(List<String> arguments, int index) {
            String cluster = arguments.get(index);
            for (int letter = 1; letter < cluster.length(); letter++) {
                char option = cluster.charAt(letter);
                String rest = cluster.substring(letter + 1);
                if (option == SCRIPT_FILE) {
                    readsAScriptFile = true;
                    return index + 1;
                }
                if (option == SCRIPT) {
                    given.add(rest.isEmpty() ? valueAt(arguments, index + 1) : rest);
                    return rest.isEmpty() ? index + 2 : index + 1;
                }
                if (option == LINE_LENGTH) {
                    return rest.isEmpty() ? index + 2 : index + 1;
                }
                if (option == IN_PLACE) {
                    return index + 1;
                }
            }
            return index + 1;
        }

        private static String valueAt(List<String> arguments, int index) {
            return index < arguments.size() ? arguments.get(index) : "";
        }
    }
}
