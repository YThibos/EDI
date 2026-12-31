package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

record InPlaceEditor(String lettersTakingTheRest, String lettersGivingTheProgram, Set<String> optionsGivingTheProgram,
        Set<String> otherLongOptions, Map<Character, Pattern> lettersTakingAnOptionalValue) {

    private static final Map<String, InPlaceEditor> BY_PROGRAM = Map.of(
            "sed", new InPlaceEditor("efl", "ef", Set.of("--expression", "--file"),
                    Set.of("--in-place", "--quiet", "--silent", "--regexp-extended", "--separate", "--null-data", "--zero-terminated",
                            "--unbuffered", "--posix", "--debug", "--sandbox", "--follow-symlinks", "--binary"),
                    Map.of()),
            "perl", new InPlaceEditor("eEMmIxCDF", "eE", Set.of(), Set.of(), Map.of(
                    '0', Pattern.compile("[xX][0-9a-fA-F]*|[0-7]*"),
                    'l', Pattern.compile("[0-7]*"),
                    'd', Pattern.compile("t?(:.*)?"))));
    private static final String IN_PLACE_OPTION = "--in-place";
    private static final String OPTIONS_END = "--";
    private static final String LONG_OPTION = "--";
    private static final String SHORT_OPTION = "-";
    private static final String VALUE_JOINED = "=";
    private static final String IN_THE_NEXT_ARGUMENT = "";
    private static final char IN_PLACE = 'i';

    static Optional<InPlaceEditor> named(String program) {
        return Optional.ofNullable(BY_PROGRAM.get(program));
    }

    boolean editsInPlace(List<String> arguments) {
        return arguments.stream().anyMatch(argument -> argument.startsWith(IN_PLACE_OPTION) || isAShortCluster(argument) && read(argument).editsInPlace());
    }

    List<String> filesEditedIn(List<ShellWord> words) {
        List<ShellWord> operands = words.stream().filter(word -> !word.text().startsWith(SHORT_OPTION)).toList();
        List<ShellWord> programs = programsAmong(words, operands);
        if (namesAnOptionItDoesNotKnow(words) || holdsAnOptionTheShellFillsIn(words) || programs.stream().anyMatch(ShellWord::mayBecomeSeveralWords)) {
            return textsOf(operands);
        }
        List<ShellWord> files = new ArrayList<>(operands);
        programs.forEach(files::remove);
        return textsOf(files);
    }

    private List<ShellWord> programsAmong(List<ShellWord> words, List<ShellWord> operands) {
        boolean given = false;
        List<ShellWord> asOperands = new ArrayList<>();
        for (int at = 0; at < words.size() && !words.get(at).text().equals(OPTIONS_END); at++) {
            Optional<String> program = programGivenBy(words.get(at).text());
            given |= program.isPresent();
            if (program.isPresent() && program.get().equals(IN_THE_NEXT_ARGUMENT) && at + 1 < words.size()) {
                asOperands.add(words.get(++at));
            }
        }
        return given || operands.isEmpty() ? asOperands : List.of(operands.getFirst());
    }

    private Optional<String> programGivenBy(String argument) {
        if (argument.startsWith(LONG_OPTION)) {
            return optionsGivingTheProgram.stream().filter(name -> argument.equals(name) || argument.startsWith(name + VALUE_JOINED)).findFirst()
                    .map(name -> argument.substring(Math.min(argument.length(), name.length() + VALUE_JOINED.length())));
        }
        return isAShortCluster(argument) ? read(argument).program() : Optional.empty();
    }

    private static boolean isAShortCluster(String argument) {
        return argument.startsWith(SHORT_OPTION) && !argument.startsWith(LONG_OPTION);
    }

    private Cluster read(String cluster) {
        int letter = 1;
        while (letter < cluster.length()) {
            char option = cluster.charAt(letter);
            if (option == IN_PLACE) {
                return new Cluster(true, Optional.empty());
            }
            if (lettersGivingTheProgram.indexOf(option) >= 0) {
                return new Cluster(false, Optional.of(cluster.substring(letter + 1)));
            }
            if (lettersTakingTheRest.indexOf(option) >= 0) {
                return new Cluster(false, Optional.empty());
            }
            letter += 1 + optionalValueLength(option, cluster.substring(letter + 1));
        }
        return new Cluster(false, Optional.empty());
    }

    private int optionalValueLength(char option, String rest) {
        Pattern value = lettersTakingAnOptionalValue.get(option);
        if (value == null) {
            return 0;
        }
        Matcher taken = value.matcher(rest);
        return taken.lookingAt() ? taken.end() : 0;
    }

    private boolean namesAnOptionItDoesNotKnow(List<ShellWord> words) {
        return textsOf(words).stream().takeWhile(argument -> !argument.equals(OPTIONS_END)).filter(argument -> argument.startsWith(LONG_OPTION))
                .map(argument -> argument.split(VALUE_JOINED, 2)[0])
                .anyMatch(name -> !optionsGivingTheProgram.contains(name) && !otherLongOptions.contains(name));
    }

    private static boolean holdsAnOptionTheShellFillsIn(List<ShellWord> words) {
        return words.stream().filter(word -> word.text().startsWith(SHORT_OPTION)).anyMatch(ShellWord::isFilledInByTheShell);
    }

    private static List<String> textsOf(List<ShellWord> words) {
        return words.stream().map(ShellWord::text).toList();
    }

    private record Cluster(boolean editsInPlace, Optional<String> program) {
    }
}
