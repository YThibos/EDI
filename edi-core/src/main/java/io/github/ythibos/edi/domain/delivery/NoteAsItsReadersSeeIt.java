package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class NoteAsItsReadersSeeIt {

    private static final String ADDITIONS = AdditionsStatement.HEADING.toLowerCase(Locale.ROOT);
    private static final String STOPS_LEFT_OUT = StopsLeftOut.HEADING.toLowerCase(Locale.ROOT);
    private static final Set<String> SECTIONS_WRITTEN_FOR_EDI = Set.of(ADDITIONS, STOPS_LEFT_OUT);
    private static final String ANY_OTHER_SECTION = "";

    private final CodeFence fence = new CodeFence();
    private String section = ANY_OTHER_SECTION;
    private int levelOfTheSection;

    private NoteAsItsReadersSeeIt() {
    }

    static String of(List<String> note) {
        NoteAsItsReadersSeeIt reader = new NoteAsItsReadersSeeIt();
        return note.stream().flatMap(reader::asItsReadersSeeIt).collect(Collectors.joining("\n"));
    }

    private Stream<String> asItsReadersSeeIt(String line) {
        boolean isText = fence.read(line) == CodeFence.Line.TEXT;
        if (isText) {
            followTheHeadingOf(line);
        }
        if (section.equals(STOPS_LEFT_OUT)) {
            return Stream.empty();
        }
        return Stream.of(isText && section.equals(ADDITIONS) ? AdditionsStatement.inPlainWords(line) : line);
    }

    private void followTheHeadingOf(String line) {
        Matcher heading = DeliveryNote.HEADING.matcher(line);
        if (heading.matches()) {
            enterTheSection(heading.group(1).length(), heading.group(2).strip().toLowerCase(Locale.ROOT));
        }
    }

    private void enterTheSection(int level, String title) {
        if (SECTIONS_WRITTEN_FOR_EDI.contains(title)) {
            section = title;
            levelOfTheSection = level;
        } else if (level <= levelOfTheSection) {
            section = ANY_OTHER_SECTION;
        }
    }
}
