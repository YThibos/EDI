package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

record ReadingOptions(String flags, String lettersTakingAValue, Set<String> longFlags, Set<String> longOptionsTakingAValue) {

    private static final String OPTIONS_END = "--";
    private static final String LONG_OPTION = "--";
    private static final String SHORT_OPTION = "-";
    private static final String JOINED_VALUE = "=";

    Optional<Given> readIn(List<String> arguments) {
        Reading reading = new Reading(arguments);
        return reading.refused ? Optional.empty() : Optional.of(new Given(reading.values, reading.operands));
    }

    record Given(List<Map.Entry<String, String>> values, List<String> operands) {

        List<String> valuesOf(Set<String> options) {
            return values.stream().filter(value -> options.contains(value.getKey())).map(Map.Entry::getValue).toList();
        }
    }

    private final class Reading {

        private final List<Map.Entry<String, String>> values = new ArrayList<>();
        private final List<String> operands = new ArrayList<>();
        private boolean refused;

        Reading(List<String> arguments) {
            int index = 0;
            while (index < arguments.size() && !refused) {
                index = readAt(arguments, index);
            }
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
            if (longFlags.contains(name)) {
                return index + 1;
            }
            if (!longOptionsTakingAValue.contains(name)) {
                refused = true;
                return index + 1;
            }
            values.add(Map.entry(name, joined < 0 ? valueAt(arguments, index + 1) : argument.substring(joined + 1)));
            return joined < 0 ? index + 2 : index + 1;
        }

        private int readShortOptions(List<String> arguments, int index) {
            String cluster = arguments.get(index);
            for (int letter = 1; letter < cluster.length(); letter++) {
                char option = cluster.charAt(letter);
                if (lettersTakingAValue.indexOf(option) >= 0) {
                    String rest = cluster.substring(letter + 1);
                    values.add(Map.entry(SHORT_OPTION + option, rest.isEmpty() ? valueAt(arguments, index + 1) : rest));
                    return rest.isEmpty() ? index + 2 : index + 1;
                }
                if (flags.indexOf(option) < 0) {
                    refused = true;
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
