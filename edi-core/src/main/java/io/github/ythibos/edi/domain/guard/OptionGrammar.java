package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

record OptionGrammar(String lettersWithAValue, String lettersWithAJoinedValue, Set<String> namesWithAValue, Set<String> otherNames) {

    private static final String LONG_OPTION = "--";
    private static final String SHORT_OPTION = "-";
    private static final String NO_VALUE = "";

    static OptionGrammar withValuesFor(String letters, String... names) {
        return new OptionGrammar(letters, "", Set.of(names), Set.of());
    }

    Reading read(List<ShellWord> words) {
        List<Option> options = new ArrayList<>();
        List<ShellWord> rest = words;
        while (!rest.isEmpty() && isAnOption(rest.getFirst())) {
            if (rest.getFirst().text().equals(LONG_OPTION)) {
                return new Reading(options, after(1, rest));
            }
            Reading one = readOne(rest);
            options.addAll(one.options());
            rest = one.rest();
        }
        return new Reading(options, rest);
    }

    private static boolean isAnOption(ShellWord word) {
        return word.text().length() > SHORT_OPTION.length() && word.text().startsWith(SHORT_OPTION);
    }

    Reading readOne(List<ShellWord> words) {
        String written = words.getFirst().text();
        List<ShellWord> rest = after(1, words);
        return written.startsWith(LONG_OPTION) ? readLong(written.substring(LONG_OPTION.length()), rest)
                : readCluster(written.substring(SHORT_OPTION.length()), rest);
    }

    private Reading readLong(String written, List<ShellWord> rest) {
        int equals = written.indexOf('=');
        if (equals >= 0) {
            return new Reading(List.of(new Option(named(written.substring(0, equals)), written.substring(equals + 1))), rest);
        }
        String name = named(written);
        return namesWithAValue.contains(name) ? takingTheNextWord(List.of(), name, rest) : new Reading(List.of(new Option(name, NO_VALUE)), rest);
    }

    private String named(String written) {
        if (namesWithAValue.contains(written) || otherNames.contains(written)) {
            return written;
        }
        List<String> abbreviated = Stream.concat(namesWithAValue.stream(), otherNames.stream()).filter(name -> name.startsWith(written)).toList();
        return abbreviated.size() == 1 ? abbreviated.getFirst() : written;
    }

    private Reading readCluster(String letters, List<ShellWord> rest) {
        List<Option> options = new ArrayList<>();
        for (int position = 0; position < letters.length(); position++) {
            String letter = letters.substring(position, position + 1);
            String joined = letters.substring(position + 1);
            if (lettersWithAValue.contains(letter) && joined.isEmpty()) {
                return takingTheNextWord(options, letter, rest);
            }
            if (lettersWithAValue.contains(letter) || lettersWithAJoinedValue.contains(letter)) {
                options.add(new Option(letter, joined));
                return new Reading(options, rest);
            }
            options.add(new Option(letter, NO_VALUE));
        }
        return new Reading(options, rest);
    }

    private static Reading takingTheNextWord(List<Option> before, String name, List<ShellWord> rest) {
        String value = rest.isEmpty() || rest.getFirst().redirectionTarget() ? NO_VALUE : rest.getFirst().text();
        return new Reading(Stream.concat(before.stream(), Stream.of(new Option(name, value))).toList(), after(1, rest));
    }

    private static List<ShellWord> after(int count, List<ShellWord> words) {
        return words.subList(Math.min(count, words.size()), words.size());
    }

    record Option(String name, String value) {
    }

    record Reading(List<Option> options, List<ShellWord> rest) {

        Reading {
            options = List.copyOf(options);
        }
    }
}
