package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

final class AwkProgram {

    private static final ReadingOptions READING_OPTIONS = new ReadingOptions("bcPrS", "Fv",
            Set.of("--characters-as-bytes", "--traditional", "--posix", "--re-interval", "--sandbox"),
            Set.of("--field-separator", "--assign"));
    private static final Pattern WRITES_OR_RUNS = Pattern.compile("\\bprintf?\\b.*[>|]|\\bsystem\\b|\\|.*\\bgetline\\b|@", Pattern.DOTALL);

    private AwkProgram() {
    }

    static boolean writesOrRuns(List<String> arguments) {
        return READING_OPTIONS.readIn(arguments)
                .flatMap(given -> given.operands().stream().findFirst())
                .map(program -> WRITES_OR_RUNS.matcher(program).find())
                .orElse(true);
    }
}
