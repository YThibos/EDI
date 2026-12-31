package io.github.ythibos.edi.domain.guard;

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
    private static final Pattern SHORT_EXPRESSION = Pattern.compile("[0-9,$!]*\\$[0-9,$!]*[a-zA-Z]");
    private static final char IN_PLACE = 'i';

    static Optional<InPlaceEditor> named(String program) {
        return Optional.ofNullable(BY_PROGRAM.get(program));
    }

    boolean editsInPlace(List<String> arguments) {
        return arguments.stream().anyMatch(argument -> argument.startsWith(IN_PLACE_OPTION) || isAShortCluster(argument) && read(argument).editsInPlace());
    }

    List<String> filesEditedIn(List<ShellWord> words, boolean argumentsFromInput) {
        return filesNamedBy(words, argumentsFromInput).orElseGet(() -> textsOf(words.stream().filter(word -> !word.text().startsWith(SHORT_OPTION)).toList()));
    }

    private Optional<List<String>> filesNamedBy(List<ShellWord> words, boolean argumentsFromInput) {
        int at = 0;
        boolean programGiven = false;
        while (at < words.size() && words.get(at).text().startsWith(SHORT_OPTION)) {
            Optional<Option> option = optionAt(words, at);
            if (option.isEmpty()) {
                return Optional.empty();
            }
            programGiven |= option.get().givesTheProgram();
            at += option.get().words();
        }
        return operandsAfterTheOptions(words.subList(at, words.size()), programGiven, argumentsFromInput);
    }

    private Optional<Option> optionAt(List<ShellWord> words, int at) {
        String text = words.get(at).text();
        if (!words.get(at).isLiteral() || text.chars().anyMatch(Character::isWhitespace) || text.equals(OPTIONS_END) || text.equals(SHORT_OPTION)) {
            return Optional.empty();
        }
        return text.startsWith(LONG_OPTION) ? longOptionAt(words, at) : shortOptionAt(words, at);
    }

    private Optional<Option> longOptionAt(List<ShellWord> words, int at) {
        String text = words.get(at).text();
        int joined = text.indexOf(VALUE_JOINED);
        String name = joined < 0 ? text : text.substring(0, joined);
        if (otherLongOptions.contains(name)) {
            return Optional.of(new Option(false, 1));
        }
        if (!optionsGivingTheProgram.contains(name)) {
            return Optional.empty();
        }
        if (joined >= 0) {
            return joined + 1 < text.length() ? Optional.of(new Option(true, 1)) : Optional.empty();
        }
        return programFollows(words, at) ? Optional.of(new Option(true, 2)) : Optional.empty();
    }

    private Optional<Option> shortOptionAt(List<ShellWord> words, int at) {
        Cluster cluster = read(words.get(at).text());
        if (cluster.takesAValue()) {
            return Optional.empty();
        }
        if (cluster.program().isEmpty()) {
            return Optional.of(new Option(false, 1));
        }
        if (!cluster.program().get().isEmpty()) {
            return Optional.of(new Option(true, 1));
        }
        return programFollows(words, at) ? Optional.of(new Option(true, 2)) : Optional.empty();
    }

    private static boolean programFollows(List<ShellWord> words, int at) {
        return at + 1 < words.size() && !words.get(at + 1).mayBecomeSeveralWords();
    }

    private static Optional<List<String>> operandsAfterTheOptions(List<ShellWord> operands, boolean programGiven, boolean argumentsFromInput) {
        if (!programGiven && !operands.isEmpty() && operands.getFirst().mayBecomeSeveralWords()) {
            return Optional.empty();
        }
        List<ShellWord> files = programGiven || operands.isEmpty() || argumentsFromInput && !isAnExpression(operands.getFirst()) ? operands
                : operands.subList(1, operands.size());
        boolean plain = files.stream().noneMatch(file -> file.text().startsWith(SHORT_OPTION) || file.startsWithAnOpenExpansion());
        return plain ? Optional.of(textsOf(files)) : Optional.empty();
    }

    private static boolean isAnExpression(ShellWord operand) {
        return operand.isLiteral() && SHORT_EXPRESSION.matcher(operand.text()).matches();
    }

    private static boolean isAShortCluster(String argument) {
        return argument.startsWith(SHORT_OPTION) && !argument.startsWith(LONG_OPTION);
    }

    private Cluster read(String cluster) {
        int letter = 1;
        while (letter < cluster.length()) {
            char option = cluster.charAt(letter);
            if (option == IN_PLACE) {
                return new Cluster(true, Optional.empty(), false);
            }
            if (lettersGivingTheProgram.indexOf(option) >= 0) {
                return new Cluster(false, Optional.of(cluster.substring(letter + 1)), false);
            }
            if (lettersTakingTheRest.indexOf(option) >= 0) {
                return new Cluster(false, Optional.empty(), letter + 1 == cluster.length());
            }
            letter += 1 + optionalValueLength(option, cluster.substring(letter + 1));
        }
        return new Cluster(false, Optional.empty(), false);
    }

    private int optionalValueLength(char option, String rest) {
        Pattern value = lettersTakingAnOptionalValue.get(option);
        if (value == null) {
            return 0;
        }
        Matcher taken = value.matcher(rest);
        return taken.lookingAt() ? taken.end() : 0;
    }

    private static List<String> textsOf(List<ShellWord> words) {
        return words.stream().flatMap(word -> spreadByItsBraces(word).stream()).map(ShellWord::text).toList();
    }

    private static List<ShellWord> spreadByItsBraces(ShellWord word) {
        try {
            return word.spreadByItsBraces();
        } catch (UntraceablePaths untraceable) {
            return List.of(word);
        }
    }

    private record Cluster(boolean editsInPlace, Optional<String> program, boolean takesAValue) {
    }

    private record Option(boolean givesTheProgram, int words) {
    }
}
