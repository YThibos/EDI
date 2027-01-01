package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class EvaluatedSubscripts {

    private static final Set<String> TAKING_NUMBERS = Set.of("let", "shift", "return", "exit", "logout", "bye", "break", "continue", "repeat", "integer", "float");
    private static final Set<String> TAKING_NAMES = Set.of("unset", "read", "getopts", "getln", "export", "declare", "typeset", "local");
    private static final Pattern SUBSCRIPTED_NAME = Pattern.compile("-?[A-Za-z_]\\w*+\\[.*", Pattern.DOTALL);
    private static final Set<String> GIVING_ANY_ATTRIBUTE = Set.of("declare", "typeset", "local");
    private static final Pattern EVALUATING_ATTRIBUTE = Pattern.compile("-\\w*[aAEFin]\\w*");
    private static final Set<String> GIVING_AN_ARRAY_OR_A_NUMBER = Set.of("readonly", "export");
    private static final Pattern ARRAY_OR_NUMBER_ATTRIBUTE = Pattern.compile("-\\w*[aAEFi]\\w*");
    private static final Pattern TESTED = Pattern.compile("-[vt](?<joined>)");
    private static final Map<String, Pattern> EVALUATING_OPTIONS = Map.of("test", TESTED, "[", TESTED, "[[", TESTED, "-v", TESTED, "-t", TESTED,
            "printf", Pattern.compile("-v(?<joined>.*)", Pattern.DOTALL),
            "print", Pattern.compile("-[A-Za-z]*?v(?<joined>.*)", Pattern.DOTALL),
            "read", Pattern.compile("-[rszqAceE]*+t(?<joined>.*)", Pattern.DOTALL));
    private static final List<String> SUBSTITUTIONS = List.of("$(", "`");
    private static final Set<String> ARITHMETIC_COMPARISONS = Set.of("-eq", "-ne", "-lt", "-le", "-gt", "-ge");

    private EvaluatedSubscripts() {
    }

    static List<ShellCommand> commandsRunBy(ShellCommand command, int nesting) {
        return Stream.of(numbers(command), subscriptedNames(command), valuesUnderAnAttribute(command), optionValues(command),
                        comparedNumbers(command), PrintedNumbers.evaluatedBy(command).stream())
                .flatMap(evaluated -> evaluated)
                .filter(evaluated -> SUBSTITUTIONS.stream().anyMatch(evaluated::contains))
                .flatMap(evaluated -> ShellParser.substitutionsIn(evaluated, nesting + 1).stream())
                .toList();
    }

    private static Stream<String> numbers(ShellCommand command) {
        return TAKING_NUMBERS.contains(command.program()) ? command.argumentTexts().stream() : Stream.empty();
    }

    private static Stream<String> subscriptedNames(ShellCommand command) {
        return TAKING_NAMES.contains(command.program())
                ? command.argumentTexts().stream().filter(argument -> SUBSCRIPTED_NAME.matcher(argument).matches())
                : Stream.empty();
    }

    private static Stream<String> valuesUnderAnAttribute(ShellCommand command) {
        List<String> arguments = command.argumentTexts();
        boolean evaluated = GIVING_ANY_ATTRIBUTE.contains(command.program()) && anyMatches(EVALUATING_ATTRIBUTE, arguments)
                || GIVING_AN_ARRAY_OR_A_NUMBER.contains(command.program()) && anyMatches(ARRAY_OR_NUMBER_ATTRIBUTE, arguments);
        return evaluated ? arguments.stream() : Stream.empty();
    }

    private static boolean anyMatches(Pattern option, List<String> arguments) {
        return arguments.stream().anyMatch(argument -> option.matcher(argument).matches());
    }

    private static Stream<String> optionValues(ShellCommand command) {
        Pattern option = EVALUATING_OPTIONS.get(command.program());
        List<String> words = wordsOf(command);
        return option == null ? Stream.empty() : IntStream.range(0, words.size()).mapToObj(at -> valueOf(option, words, at)).flatMap(Optional::stream);
    }

    private static Optional<String> valueOf(Pattern option, List<String> words, int at) {
        Matcher written = option.matcher(words.get(at));
        if (!written.matches()) {
            return Optional.empty();
        }
        String joined = written.group("joined");
        return joined.isEmpty() ? words.stream().skip(at + 1L).findFirst() : Optional.of(joined);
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
