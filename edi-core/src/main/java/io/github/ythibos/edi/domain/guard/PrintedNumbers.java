package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

record PrintedNumbers(String format, List<String> values) {

    private static final Pattern PRINTF_VARIABLE = Pattern.compile("-v(?<joined>.*)", Pattern.DOTALL);
    private static final Pattern PRINT_FORMAT = Pattern.compile("-[A-Za-z]*?f(?<joined>.*)", Pattern.DOTALL);
    private static final String JOINED = "joined";
    private static final String END_OF_OPTIONS = "--";
    private static final Pattern CONVERSION = Pattern.compile("%(?:%|(?<position>\\d++\\$)?+[-+ #0']*+(?<width>\\*|\\d++)?+(?:\\.(?<precision>\\*|\\d*+))?+[hlLjzt]*+"
            + "(?<kind>\\([^)]*+\\)T|[A-Za-z]))");
    private static final String TAKEN_FROM_A_VALUE = "*";
    private static final String TEXT_KINDS = "sbqQc";

    static List<String> evaluatedBy(ShellCommand command) {
        return switch (command.program()) {
            case "printf" -> ofPrintf(command.argumentTexts()).evaluated();
            case "print" -> ofPrint(command.argumentTexts()).evaluated();
            default -> List.of();
        };
    }

    private static PrintedNumbers ofPrintf(List<String> arguments) {
        int at = 0;
        Matcher variable = PRINTF_VARIABLE.matcher(arguments.isEmpty() ? "" : arguments.getFirst());
        if (variable.matches()) {
            at += variable.group(JOINED).isEmpty() ? 2 : 1;
        }
        at += at < arguments.size() && arguments.get(at).equals(END_OF_OPTIONS) ? 1 : 0;
        return at < arguments.size() ? new PrintedNumbers(arguments.get(at), arguments.subList(at + 1, arguments.size())) : new PrintedNumbers("", List.of());
    }

    private static PrintedNumbers ofPrint(List<String> arguments) {
        for (int at = 0; at < arguments.size(); at++) {
            Matcher option = PRINT_FORMAT.matcher(arguments.get(at));
            if (option.matches()) {
                List<String> after = arguments.subList(at + 1, arguments.size());
                boolean joined = !option.group(JOINED).isEmpty();
                return joined || after.isEmpty() ? new PrintedNumbers(option.group(JOINED), withoutOptions(after))
                        : new PrintedNumbers(after.getFirst(), withoutOptions(after.subList(1, after.size())));
            }
        }
        return new PrintedNumbers("", List.of());
    }

    private static List<String> withoutOptions(List<String> arguments) {
        return arguments.stream().dropWhile(argument -> argument.startsWith("-")).toList();
    }

    private List<String> evaluated() {
        List<Boolean> takesANumber = new ArrayList<>();
        for (MatchResult conversion : CONVERSION.matcher(format).results().toList()) {
            if (conversion.group("position") != null) {
                return values;
            }
            takesANumber.addAll(takenBy(conversion));
        }
        return IntStream.range(0, takesANumber.isEmpty() ? 0 : values.size()).filter(at -> takesANumber.get(at % takesANumber.size())).mapToObj(values::get).toList();
    }

    private static List<Boolean> takenBy(MatchResult conversion) {
        List<Boolean> takesANumber = new ArrayList<>();
        if (TAKEN_FROM_A_VALUE.equals(conversion.group("width"))) {
            takesANumber.add(true);
        }
        if (TAKEN_FROM_A_VALUE.equals(conversion.group("precision"))) {
            takesANumber.add(true);
        }
        if (conversion.group("kind") != null) {
            takesANumber.add(!TEXT_KINDS.contains(conversion.group("kind")));
        }
        return takesANumber;
    }
}
