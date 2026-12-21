package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StepText {

    private static final Pattern MARKUP = Pattern.compile(
            "(?<ticks>`+)(?<code>.+?)(?<!`)\\k<ticks>(?!`)"
                    + "|!?\\[(?<text>[^\\]]*)]\\((?:<(?<enclosed>[^>]+)>|(?<target>[^)\\s]+))(?:\\s+\"[^\"]*\")?\\)"
                    + "|<(?<auto>[a-zA-Z][\\w+.-]*:[^>\\s]+)>"
                    + "|(?<bare>\\b[a-zA-Z][\\w+.-]*://[^\\s<>]*[^\\s<>.,;:!?)'\"])");
    private static final String PADDING = " ";

    private StepText() {
    }

    public static List<StepPiece> piecesOf(String written) {
        List<StepPiece> pieces = new ArrayList<>();
        Matcher markup = MARKUP.matcher(written);
        int at = 0;
        while (markup.find()) {
            proseBetween(written, at, markup.start()).ifPresent(pieces::add);
            pieces.add(pieceOf(markup));
            at = markup.end();
        }
        proseBetween(written, at, written.length()).ifPresent(pieces::add);
        return List.copyOf(pieces);
    }

    private static Optional<StepPiece> proseBetween(String written, int start, int end) {
        return start < end ? Optional.of(new StepPiece.Prose(written.substring(start, end))) : Optional.empty();
    }

    private static StepPiece pieceOf(Matcher markup) {
        if (markup.group("code") != null) {
            return new StepPiece.Code(withoutItsPadding(markup.group("code")));
        }
        if (markup.group("text") != null) {
            String target = markup.group("enclosed") != null ? markup.group("enclosed") : markup.group("target");
            return new StepPiece.Link(markup.group("text"), StepReference.to(target));
        }
        String address = markup.group("auto") != null ? markup.group("auto") : markup.group("bare");
        return new StepPiece.Link(address, StepReference.to(address));
    }

    private static String withoutItsPadding(String code) {
        boolean padded = code.length() > 2 && code.startsWith(PADDING) && code.endsWith(PADDING) && !code.isBlank();
        return padded ? code.substring(1, code.length() - 1) : code;
    }
}
