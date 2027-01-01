package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.regex.Pattern;

final class ArithmeticAssignments {

    private static final Pattern ASSIGNMENT = Pattern.compile("(?:\\+\\+|--)\\s*+(?<counted>[A-Za-z_]\\w*+)"
            + "|(?<!\\w)(?<assigned>[A-Za-z_]\\w*+)(?:\\[[^\\]]*+\\])?+\\s*+(?:(?:[-+*/%&^|]|<<|>>)?=(?!=)|\\+\\+|--)");

    private ArithmeticAssignments() {
    }

    static List<String> namesIn(String expression) {
        return ASSIGNMENT.matcher(expression).results()
                .map(assignment -> assignment.group("counted") == null ? assignment.group("assigned") : assignment.group("counted"))
                .toList();
    }
}
