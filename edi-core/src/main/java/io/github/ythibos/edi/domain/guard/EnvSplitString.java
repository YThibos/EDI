package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class EnvSplitString {

    private static final String SEPARATORS = " \t\n\u000b\f\r";
    private static final String ESCAPED_AS_THEMSELVES = "\"#$'\\";
    private static final String ESCAPED_IN_SINGLE_QUOTES = "'\\";
    private static final Map<Character, Character> CONTROLS = Map.of('f', '\f', 'n', '\n', 'r', '\r', 't', '\t', 'v', '\u000b');
    private static final Pattern VARIABLE = Pattern.compile("\\$\\{[A-Za-z_][A-Za-z0-9_]*\\}");
    private static final char UNQUOTED = '\0';
    private static final char NOTHING_FOLLOWS = '\0';

    private final String text;
    private final StringBuilder words = new StringBuilder();
    private int position;
    private char quote = UNQUOTED;
    private boolean insideAWord;

    private EnvSplitString(String text) {
        this.text = text;
    }

    static List<ShellWord> wordsOf(String text, int nesting) {
        EnvSplitString split = new EnvSplitString(text);
        split.quoteEachWordForTheShell();
        return ShellParser.simpleCommandsIn(split.words.toString(), nesting).stream().flatMap(List::stream).toList();
    }

    private void quoteEachWordForTheShell() {
        while (position < text.length()) {
            char character = text.charAt(position);
            if (character == '\\') {
                readEscape();
            } else if (character == '$' && quote != '\'') {
                readVariable();
            } else if (quote == UNQUOTED && (SEPARATORS.indexOf(character) >= 0 || character == '#' && !insideAWord)) {
                readSeparatorOrComment(character);
            } else if (character == quote || quote == UNQUOTED && (character == '\'' || character == '"')) {
                turnQuote(character);
            } else {
                add(character);
                position++;
            }
        }
    }

    private void readEscape() {
        char escaped = position + 1 < text.length() ? text.charAt(position + 1) : NOTHING_FOLLOWS;
        if (quote == '\'' && ESCAPED_IN_SINGLE_QUOTES.indexOf(escaped) < 0) {
            add('\\');
            position++;
        } else if (escaped == 'c' && quote == UNQUOTED) {
            position = text.length();
        } else {
            readEscaped(escaped);
            position += 2;
        }
    }

    private void readEscaped(char escaped) {
        if (escaped == '_' && quote == UNQUOTED) {
            endWord();
        } else if (escaped == '_') {
            add(' ');
        } else if (ESCAPED_AS_THEMSELVES.indexOf(escaped) >= 0) {
            add(escaped);
        } else if (CONTROLS.containsKey(escaped)) {
            add(CONTROLS.get(escaped));
        } else {
            throw refusedByEnv();
        }
    }

    private void readVariable() {
        Matcher variable = VARIABLE.matcher(text).region(position, text.length());
        if (!variable.lookingAt()) {
            throw refusedByEnv();
        }
        startWord();
        words.append(variable.group());
        position = variable.end();
    }

    private void readSeparatorOrComment(char character) {
        endWord();
        position = character == '#' ? text.length() : position + 1;
    }

    private void turnQuote(char character) {
        startWord();
        quote = quote == UNQUOTED ? character : UNQUOTED;
        position++;
    }

    private void add(char character) {
        startWord();
        words.append(character == '\'' ? "\\'" : "'" + character + "'");
    }

    private void startWord() {
        if (!insideAWord) {
            words.append(" ''");
        }
        insideAWord = true;
    }

    private void endWord() {
        insideAWord = false;
    }

    private static UnreadableCommand refusedByEnv() {
        return new UnreadableCommand("The string env -S splits holds a sequence env does not take, so the guard cannot tell what env runs.");
    }
}
