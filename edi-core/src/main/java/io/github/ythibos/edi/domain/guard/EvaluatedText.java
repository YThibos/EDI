package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

record EvaluatedText(String withUnknownValues, String withTheOperandsAsValues) {

    private static final String OPENING = "${";
    private static final char CLOSING = '}';
    private static final char ESCAPE = '\\';
    private static final int NEVER = -1;
    private static final String NAME = "(?:\\\\?\\([^)]*+\\))?+(?:\\\\?[#!^=~])*+(?<name>\\w++|\\\\?[@*])";
    private static final Pattern NAMED = Pattern.compile(NAME + ".*", Pattern.DOTALL);
    private static final Pattern WITH_AN_OPERAND = Pattern.compile(NAME + "(?:\\\\?\\[[^]]*+])?+:?\\\\?[-=+?](?<operand>.*)", Pattern.DOTALL);
    private static final String WITHOUT_A_NAME = "value";
    private static final Pattern SEPARATOR = Pattern.compile("[;|&\\n(]");

    static EvaluatedText of(List<ShellWord> words) {
        String handedOver = words.stream().map(ShellWord::pattern).collect(Collectors.joining(" "));
        return new EvaluatedText(expanded(handedOver, EvaluatedText::unknownValueOf), expanded(handedOver, EvaluatedText::operandOf));
    }

    List<ShellCommand> commandsIn(int nesting) {
        return Stream.of(withUnknownValues, withTheOperandsAsValues).map(ShellWord::withoutEscapes).distinct()
                .flatMap(text -> ShellScript.commandsIn(text, nesting).stream())
                .toList();
    }

    private static String expanded(String pattern, UnaryOperator<String> valueOf) {
        StringBuilder expanded = new StringBuilder();
        int at = 0;
        while (at < pattern.length()) {
            int close = pattern.startsWith(OPENING, at) ? closeOf(pattern, at) : NEVER;
            int end = close == NEVER ? Math.min(at + lengthAt(pattern, at), pattern.length()) : close + 1;
            expanded.append(close == NEVER ? pattern.substring(at, end) : valueOf.apply(pattern.substring(at + OPENING.length(), close)));
            at = end;
        }
        return expanded.toString();
    }

    private static int closeOf(String pattern, int open) {
        int depth = 0;
        for (int at = open; at < pattern.length(); at += lengthAt(pattern, at)) {
            depth += pattern.startsWith(OPENING, at) ? 1 : 0;
            depth -= pattern.charAt(at) == CLOSING ? 1 : 0;
            if (depth == 0) {
                return at;
            }
        }
        return NEVER;
    }

    private static int lengthAt(String pattern, int at) {
        return pattern.charAt(at) == ESCAPE ? 2 : 1;
    }

    private static String unknownValueOf(String expansion) {
        Matcher named = NAMED.matcher(expansion);
        return OPENING + (named.matches() ? named.group("name") : WITHOUT_A_NAME) + CLOSING;
    }

    private static String operandOf(String expansion) {
        Matcher given = WITH_AN_OPERAND.matcher(expansion);
        if (given.matches()) {
            return expanded(given.group("operand"), EvaluatedText::operandOf);
        }
        return SEPARATOR.matcher(expansion).find() ? expanded(expansion, EvaluatedText::operandOf) : unknownValueOf(expansion);
    }
}
