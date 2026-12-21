package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class StepText {

    private static final Pattern LINK = Pattern.compile(
            "!?\\[(?<text>[^\\]]*+)]\\((?:<(?<enclosed>[^>]++)>|(?<target>[^)\\s]++))(?:\\s++\"[^\"]*+\")?\\)"
                    + "|<(?<auto>[a-zA-Z][\\w+.-]*+:[^>\\s]++)>"
                    + "|(?<bare>\\b[a-zA-Z][\\w+.-]*+://[^\\s<>]++)");
    private static final char BACKTICK = '`';
    private static final int NONE = -1;
    private static final String PADDING = " ";
    private static final String CLOSES_A_SENTENCE = ".,;:!?)'\"";

    private StepText() {
    }

    public static List<StepPiece> piecesOf(String written) {
        List<StepPiece> pieces = new ArrayList<>();
        Matcher links = LINK.matcher(written);
        Optional<Markup> link = nextLink(links, written, 0);
        int at = 0;
        Optional<Markup> next = earlierOf(nextCodeSpan(written, at), link);
        while (next.isPresent()) {
            proseBetween(written, at, next.get().start()).ifPresent(pieces::add);
            pieces.add(next.get().piece());
            at = next.get().end();
            link = linkAtOrAfter(at, link, links, written);
            next = earlierOf(nextCodeSpan(written, at), link);
        }
        proseBetween(written, at, written.length()).ifPresent(pieces::add);
        return List.copyOf(pieces);
    }

    private static Optional<Markup> nextLink(Matcher links, String written, int from) {
        if (from > written.length() || !links.find(from)) {
            return Optional.empty();
        }
        return Optional.of(linkFoundBy(links));
    }

    private static Optional<Markup> earlierOf(Optional<Markup> codeSpan, Optional<Markup> link) {
        return Stream.of(codeSpan, link).flatMap(Optional::stream).min(Comparator.comparingInt(Markup::start));
    }

    private static Optional<Markup> nextCodeSpan(String written, int from) {
        int opening = written.indexOf(BACKTICK, from);
        while (opening != NONE) {
            int ticks = CodeSpans.runOfBackticksAt(written, opening);
            int closing = CodeSpans.closingRunOf(written, opening + ticks, ticks);
            if (closing != NONE) {
                return Optional.of(new Markup(opening, closing + ticks, new StepPiece.Code(withoutItsPadding(written.substring(opening + ticks, closing)))));
            }
            opening = written.indexOf(BACKTICK, opening + ticks);
        }
        return Optional.empty();
    }

    private static Optional<StepPiece> proseBetween(String written, int start, int end) {
        return start < end ? Optional.of(new StepPiece.Prose(written.substring(start, end))) : Optional.empty();
    }

    private static Optional<Markup> linkAtOrAfter(int at, Optional<Markup> found, Matcher links, String written) {
        return found.filter(link -> link.start() >= at).or(() -> nextLink(links, written, at));
    }

    private static Markup linkFoundBy(Matcher link) {
        if (link.group("text") != null) {
            String target = link.group("enclosed") != null ? link.group("enclosed") : link.group("target");
            return new Markup(link.start(), link.end(), new StepPiece.Link(link.group("text"), StepReference.to(target)));
        }
        if (link.group("auto") != null) {
            return new Markup(link.start(), link.end(), new StepPiece.Link(link.group("auto"), StepReference.to(link.group("auto"))));
        }
        String address = withoutTheClosingPunctuation(link.group("bare"));
        return new Markup(link.start(), link.start() + address.length(), new StepPiece.Link(address, StepReference.to(address)));
    }

    private static String withoutItsPadding(String code) {
        boolean padded = code.length() > 2 && code.startsWith(PADDING) && code.endsWith(PADDING) && !code.isBlank();
        return padded ? code.substring(1, code.length() - 1) : code;
    }

    private static String withoutTheClosingPunctuation(String address) {
        int end = address.length();
        while (end > 0 && CLOSES_A_SENTENCE.indexOf(address.charAt(end - 1)) >= 0) {
            end--;
        }
        return address.substring(0, end);
    }

    private record Markup(int start, int end, StepPiece piece) {
    }
}
