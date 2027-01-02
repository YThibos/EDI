package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

record PrintedNumbers(String format, boolean sorted, List<String> values) {

    private static final Pattern PRINTF_VARIABLE = Pattern.compile("-v(?<joined>.*)", Pattern.DOTALL);
    private static final Pattern PRINT_OPTION_WITH_A_VALUE = Pattern.compile("-[A-Za-z]*?(?<letter>[CfuvxX])(?<joined>.*)", Pattern.DOTALL);
    private static final Pattern SORTING_PRINT_OPTION = Pattern.compile("-[A-Za-z&&[^CfuvxX]]*?[oO].*", Pattern.DOTALL);
    private static final String FORMAT = "f";
    private static final String JOINED = "joined";
    private static final Pattern PRINT_OPTION = Pattern.compile("-[^-\\d].*", Pattern.DOTALL);
    private static final Set<String> ENDS_OF_OPTIONS = Set.of("-", "--");
    private static final Pattern CONVERSION = Pattern.compile("%(?:%|(?:\\d++\\$)?+[-+ #0']*+(?<width>\\*(?:\\d++\\$)?+|\\d++)?+(?:\\.(?<precision>\\*(?:\\d++\\$)?+|\\d*+))?+[hlLjzt]*+"
            + "(?<kind>\\([^)]*+\\)T|[A-Za-z])?+)");
    private static final String NUMBERED_VALUE = "$";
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
        PrintedNumbers read = new PrintedNumbers("", false, arguments).afterTheVariable().afterTheEndOfTheOptions();
        return new PrintedNumbers(read.valueAt(0), false, read.valuesFrom(1));
    }

    private PrintedNumbers afterTheVariable() {
        Matcher variable = PRINTF_VARIABLE.matcher(valueAt(0));
        return variable.matches() ? new PrintedNumbers(format, sorted, valuesFrom(variable.group(JOINED).isEmpty() ? 2 : 1)) : this;
    }

    private String valueAt(int index) {
        return valuesFrom(index).stream().findFirst().orElse("");
    }

    private List<String> valuesFrom(int first) {
        return values.stream().skip(first).toList();
    }

    private PrintedNumbers afterTheEndOfTheOptions() {
        boolean ended = ENDS_OF_OPTIONS.contains(valueAt(0));
        return ended ? new PrintedNumbers(format, sorted, valuesFrom(1)) : this;
    }

    private static PrintedNumbers ofPrint(List<String> arguments) {
        PrintedNumbers read = new PrintedNumbers("", false, arguments);
        while (read.startsWithAnOption()) {
            read = read.afterAnOption();
        }
        return read.afterTheEndOfTheOptions();
    }

    private boolean startsWithAnOption() {
        return PRINT_OPTION.matcher(valueAt(0)).matches();
    }

    private PrintedNumbers afterAnOption() {
        boolean sorts = sorted || SORTING_PRINT_OPTION.matcher(valueAt(0)).matches();
        Matcher valued = PRINT_OPTION_WITH_A_VALUE.matcher(valueAt(0));
        if (!valued.matches()) {
            return new PrintedNumbers(format, sorts, valuesFrom(1));
        }
        boolean givesTheFormat = valued.group("letter").equals(FORMAT);
        boolean takesTheNextWord = valued.group(JOINED).isEmpty();
        return new PrintedNumbers(givesTheFormat ? valueOf(valued) : format, sorts, valuesFrom(takesTheNextWord ? 2 : 1));
    }

    private String valueOf(Matcher option) {
        String joined = option.group(JOINED);
        return joined.isEmpty() ? valueAt(1) : joined;
    }

    private List<String> evaluated() {
        List<Boolean> takesANumber = new ArrayList<>();
        for (MatchResult conversion : CONVERSION.matcher(format).results().toList()) {
            if (conversion.group().contains(NUMBERED_VALUE)) {
                return values;
            }
            takesANumber.addAll(takenBy(conversion));
        }
        if (sorted && takesANumber.contains(true)) {
            return values;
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
