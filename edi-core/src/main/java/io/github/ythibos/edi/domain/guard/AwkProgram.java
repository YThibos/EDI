package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

final class AwkProgram {

    private static final ReadingOptions READING_OPTIONS = new ReadingOptions("bcPrS", "Fv",
            Set.of("--characters-as-bytes", "--traditional", "--posix", "--re-interval", "--sandbox"),
            Set.of("--field-separator", "--assign"));
    private static final Pattern WRITES_OR_RUNS = Pattern.compile(
            "\\bprintf?\\b[^;{}\\n]*[>|]|\\bsystem\\s*\\(|\\|\\s*(getline\\b|&)|@\\s*(include|load)\\b");
    private static final char STRING = '"';
    private static final char REGEX = '/';
    private static final char ESCAPE = '\\';
    private static final String EMPTY_STRING = "\"\"";
    private static final String EMPTY_REGEX = "//";
    private static final String BEFORE_A_REGEX = "(,;{}!~&|=?:";

    private AwkProgram() {
    }

    static boolean writesOrRuns(List<String> arguments) {
        return READING_OPTIONS.readIn(arguments)
                .flatMap(given -> given.operands().stream().findFirst())
                .map(AwkProgram::withoutLiterals)
                .map(program -> WRITES_OR_RUNS.matcher(program).find())
                .orElse(true);
    }

    private static String withoutLiterals(String program) {
        StringBuilder kept = new StringBuilder();
        int index = 0;
        while (index < program.length()) {
            char next = program.charAt(index);
            if (next == STRING) {
                index = pastTheLiteral(program, index, STRING);
                kept.append(EMPTY_STRING);
            } else if (next == REGEX && aRegexMayStartAfter(kept)) {
                index = pastTheLiteral(program, index, REGEX);
                kept.append(EMPTY_REGEX);
            } else {
                kept.append(next);
                index++;
            }
        }
        return kept.toString();
    }

    private static int pastTheLiteral(String program, int start, char end) {
        int index = start + 1;
        while (index < program.length() && program.charAt(index) != end) {
            index += program.charAt(index) == ESCAPE ? 2 : 1;
        }
        return index + 1;
    }

    private static boolean aRegexMayStartAfter(CharSequence kept) {
        String before = kept.toString().stripTrailing();
        return before.isEmpty() || BEFORE_A_REGEX.indexOf(before.charAt(before.length() - 1)) >= 0;
    }
}
