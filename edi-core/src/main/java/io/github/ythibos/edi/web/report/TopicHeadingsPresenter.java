package io.github.ythibos.edi.web.report;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.reply.HeadingFrame;
import io.github.ythibos.edi.domain.reply.TopicHeading;
import io.github.ythibos.edi.domain.reply.TopicHeadings;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class TopicHeadingsPresenter implements TextPresenter<TopicHeadings> {

    private static final String MARGIN = "  ";
    private static final int TEXT_COLUMNS = HeadingFrame.INNER_COLUMNS - 2 * MARGIN.length();
    private static final String BETWEEN_HEADINGS = "\n";

    @Override
    public Class<TopicHeadings> presents() {
        return TopicHeadings.class;
    }

    @Override
    public String text(TopicHeadings topics) {
        return topics.headings().stream().map(TopicHeadingsPresenter::boxed).collect(Collectors.joining(BETWEEN_HEADINGS));
    }

    private static String boxed(TopicHeading heading) {
        Stream<String> rows = titleLines(heading).stream().map(TopicHeadingsPresenter::row);
        return Stream.of(Stream.of(HeadingFrame.TOP), rows, Stream.of(HeadingFrame.BOTTOM))
                .flatMap(lines -> lines)
                .collect(Collectors.joining("\n", "", "\n"));
    }

    private static List<String> titleLines(TopicHeading heading) {
        String numbering = heading.numbering();
        String title = withEveryWordWithin(TEXT_COLUMNS - numbering.length(), Glyphs.safe(heading.titleInCapitals()));
        return WordWrap.hanging(title, TEXT_COLUMNS, numbering, " ".repeat(numbering.length()));
    }

    private static String withEveryWordWithin(int columns, String title) {
        return Arrays.stream(title.split(" ")).flatMap(word -> piecesOf(word, columns)).collect(Collectors.joining(" "));
    }

    private static Stream<String> piecesOf(String word, int columns) {
        return IntStream.iterate(0, start -> start < word.length(), start -> start + columns)
                .mapToObj(start -> word.substring(start, Math.min(word.length(), start + columns)));
    }

    private static String row(String text) {
        return HeadingFrame.SIDE + MARGIN + text + " ".repeat(TEXT_COLUMNS - WordWrap.columns(text)) + MARGIN + HeadingFrame.SIDE;
    }
}
