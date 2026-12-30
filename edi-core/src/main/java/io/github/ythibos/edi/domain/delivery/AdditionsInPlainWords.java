package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.stream.Collectors;

final class AdditionsInPlainWords {

    private static final String TITLE = AdditionsStatement.HEADING.toLowerCase(Locale.ROOT);
    private static final int OUTSIDE_THE_SECTION = 0;

    private final CodeFence fence = new CodeFence();
    private int levelOfTheSection = OUTSIDE_THE_SECTION;

    private AdditionsInPlainWords() {
    }

    static String of(List<String> note) {
        AdditionsInPlainWords reader = new AdditionsInPlainWords();
        return note.stream().map(reader::asItsReadersSeeIt).collect(Collectors.joining("\n"));
    }

    private String asItsReadersSeeIt(String line) {
        if (fence.read(line) != CodeFence.Line.TEXT) {
            return line;
        }
        followTheHeadingOf(line);
        return isInTheSection() ? AdditionsStatement.inPlainWords(line) : line;
    }

    private void followTheHeadingOf(String line) {
        Matcher heading = DeliveryNote.HEADING.matcher(line);
        if (heading.matches()) {
            levelOfTheSection = levelAfter(heading.group(1).length(), heading.group(2));
        }
    }

    private int levelAfter(int level, String title) {
        if (title.strip().toLowerCase(Locale.ROOT).equals(TITLE)) {
            return level;
        }
        return isInTheSection() && level > levelOfTheSection ? levelOfTheSection : OUTSIDE_THE_SECTION;
    }

    private boolean isInTheSection() {
        return levelOfTheSection != OUTSIDE_THE_SECTION;
    }
}
