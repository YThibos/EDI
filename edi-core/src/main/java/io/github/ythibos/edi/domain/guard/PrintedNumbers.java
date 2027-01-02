package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

record PrintedNumbers(String format, List<String> values) {

    private static final Pattern PRINTF_VARIABLE = Pattern.compile("-v(?<joined>.*)", Pattern.DOTALL);
    private static final Pattern PRINT_OPTION_WITH_A_VALUE = Pattern.compile("-[A-Za-z]*?(?<letter>[CfuvxX])(?<joined>.*)", Pattern.DOTALL);
    private static final String FORMAT = "f";
    private static final String JOINED = "joined";
    private static final String END_OF_OPTIONS = "--";
    private static final Set<String> ENDS_OF_PRINT_OPTIONS = Set.of("-", END_OF_OPTIONS);
    private static final Pattern CONVERSION = Pattern.compile("%(?:%|(?:\\d++\\$)?+[-+ #0']*+(?<width>\\*(?:\\d++\\$)?+|\\d++)?+(?:\\.(?<precision>\\*(?:\\d++\\$)?+|\\d*+))?+[hlLjzt]*+"
            + "(?<kind>\\([^)]*+\\)T|[A-Za-z]))");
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
        int at = 0;
        Matcher variable = PRINTF_VARIABLE.matcher(arguments.isEmpty() ? "" : arguments.getFirst());
        if (variable.matches()) {
            at += variable.group(JOINED).isEmpty() ? 2 : 1;
        }
        at += at < arguments.size() && arguments.get(at).equals(END_OF_OPTIONS) ? 1 : 0;
        return at < arguments.size() ? new PrintedNumbers(arguments.get(at), arguments.subList(at + 1, arguments.size())) : new PrintedNumbers("", List.of());
    }

    private static PrintedNumbers ofPrint(List<String> arguments) {
        String format = "";
        int at = 0;
        while (at < arguments.size() && arguments.get(at).startsWith("-")) {
            String option = arguments.get(at++);
            if (ENDS_OF_PRINT_OPTIONS.contains(option)) {
                break;
            }
            Matcher valued = PRINT_OPTION_WITH_A_VALUE.matcher(option);
            if (valued.matches()) {
                boolean apart = valued.group(JOINED).isEmpty() && at < arguments.size();
                String value = apart ? arguments.get(at++) : valued.group(JOINED);
                format = valued.group("letter").equals(FORMAT) ? value : format;
            }
        }
        return new PrintedNumbers(format, arguments.subList(at, arguments.size()));
    }

    private List<String> evaluated() {
        List<Boolean> takesANumber = new ArrayList<>();
        for (MatchResult conversion : CONVERSION.matcher(format).results().toList()) {
            if (conversion.group().contains(NUMBERED_VALUE)) {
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
