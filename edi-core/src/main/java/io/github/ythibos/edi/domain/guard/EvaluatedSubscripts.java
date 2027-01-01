package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class EvaluatedSubscripts {

    private static final String LET = "let";
    private static final Set<String> TAKING_NAMES = Set.of("unset", "read", "getopts", "export", "declare", "typeset", "local");
    private static final Pattern SUBSCRIPTED_NAME = Pattern.compile("[A-Za-z_]\\w*+\\[.*", Pattern.DOTALL);
    private static final Set<String> GIVING_ANY_ATTRIBUTE = Set.of("declare", "typeset", "local");
    private static final Set<String> GIVING_AN_ARRAY = Set.of("readonly", "export");
    private static final Pattern EVALUATING_ATTRIBUTE = Pattern.compile("-\\w*[aAin]\\w*");
    private static final Pattern ARRAY_ATTRIBUTE = Pattern.compile("-\\w*[aA]\\w*");
    private static final String PRINTF = "printf";
    private static final String A_VARIABLE = "-v";
    private static final Set<String> TAKING_A_VARIABLE = Set.of(PRINTF, "test", "[", "[[", A_VARIABLE);
    private static final List<String> SUBSTITUTIONS = List.of("$(", "`");
    private static final Set<String> ARITHMETIC_COMPARISONS = Set.of("-eq", "-ne", "-lt", "-le", "-gt", "-ge");

    private EvaluatedSubscripts() {
    }

    static List<ShellCommand> commandsRunBy(ShellCommand command, int nesting) {
        return Stream.of(arithmeticOfLet(command), subscriptedNames(command), valuesUnderAnAttribute(command), variablesAfterAnOption(command),
                        comparedNumbers(command))
                .flatMap(evaluated -> evaluated)
                .filter(evaluated -> SUBSTITUTIONS.stream().anyMatch(evaluated::contains))
                .flatMap(evaluated -> ShellParser.substitutionsIn(evaluated, nesting + 1).stream())
                .toList();
    }

    private static Stream<String> arithmeticOfLet(ShellCommand command) {
        return command.runs(LET) ? command.argumentTexts().stream() : Stream.empty();
    }

    private static Stream<String> subscriptedNames(ShellCommand command) {
        return TAKING_NAMES.contains(command.program())
                ? command.argumentTexts().stream().filter(argument -> SUBSCRIPTED_NAME.matcher(argument).matches())
                : Stream.empty();
    }

    private static Stream<String> valuesUnderAnAttribute(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        boolean evaluated = GIVING_ANY_ATTRIBUTE.contains(command.program()) && anyMatches(EVALUATING_ATTRIBUTE, arguments)
                || GIVING_AN_ARRAY.contains(command.program()) && anyMatches(ARRAY_ATTRIBUTE, arguments);
        return evaluated ? arguments.stream() : Stream.empty();
    }

    private static boolean anyMatches(Pattern option, List<String> arguments) {
        return arguments.stream().anyMatch(argument -> option.matcher(argument).matches());
    }

    private static Stream<String> variablesAfterAnOption(ShellCommand command) {
        if (!TAKING_A_VARIABLE.contains(command.program())) {
            return Stream.empty();
        }
        List<String> words = wordsOf(command);
        Stream<String> apart = IntStream.range(1, words.size()).filter(at -> words.get(at - 1).equals(A_VARIABLE)).mapToObj(words::get);
        Stream<String> joined = words.stream().skip(1).limit(1).filter(word -> command.runs(PRINTF) && word.startsWith(A_VARIABLE));
        return Stream.concat(apart, joined);
    }

    private static Stream<String> comparedNumbers(ShellCommand command) {
        List<String> words = wordsOf(command);
        return IntStream.range(0, words.size())
                .filter(at -> at > 0 && ARITHMETIC_COMPARISONS.contains(words.get(at - 1))
                        || at + 1 < words.size() && ARITHMETIC_COMPARISONS.contains(words.get(at + 1)))
                .mapToObj(words::get);
    }

    private static List<String> wordsOf(ShellCommand command) {
        return Stream.concat(Stream.of(command.programAsWritten()), command.argumentTexts().stream()).toList();
    }
}
