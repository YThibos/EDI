package io.github.ythibos.edi.adapter.pipeline;

import java.util.ArrayList;
import java.util.List;

final class UnitWordReader {

    private static final char ESCAPE = '\\';
    private static final char NO_QUOTE = 0;
    private static final String WRITTEN_PERCENT = "%%";
    private static final String PERCENT = "%";

    private final List<String> words = new ArrayList<>();
    private final StringBuilder word = new StringBuilder();
    private char openQuote = NO_QUOTE;
    private boolean escaped;

    private UnitWordReader() {
    }

    static List<String> wordsOf(String written) {
        UnitWordReader reader = new UnitWordReader();
        written.chars().forEach(next -> reader.read((char) next));
        reader.endTheWord();
        return List.copyOf(reader.words);
    }

    private void read(char next) {
        if (escaped) {
            readEscaped(next);
        } else if (next == ESCAPE) {
            escaped = true;
        } else if (openQuote == NO_QUOTE) {
            readOutsideQuotes(next);
        } else {
            readInsideQuotes(next);
        }
    }

    private void readEscaped(char next) {
        word.append(next);
        escaped = false;
    }

    private void readOutsideQuotes(char next) {
        if (next == '"' || next == '\'') {
            openQuote = next;
        } else if (Character.isWhitespace(next)) {
            endTheWord();
        } else {
            word.append(next);
        }
    }

    private void readInsideQuotes(char next) {
        if (next == openQuote) {
            openQuote = NO_QUOTE;
        } else {
            word.append(next);
        }
    }

    private void endTheWord() {
        if (!word.isEmpty()) {
            words.add(word.toString().replace(WRITTEN_PERCENT, PERCENT));
            word.setLength(0);
        }
    }
}
