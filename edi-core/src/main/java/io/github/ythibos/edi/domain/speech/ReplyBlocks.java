package io.github.ythibos.edi.domain.speech;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.reply.HeadingFrame;
import io.github.ythibos.edi.domain.reply.TopicHeading;

final class ReplyBlocks {

    private static final Pattern FENCE_OPENING = Pattern.compile("\\h*+(`{3,}+(?![^`]*+`)|~{3,}+)\\h*+([^`\\h]*+).*");
    private static final Pattern TABLE_DELIMITER_ROW = Pattern.compile("\\h*\\|?\\h*:?-+:?\\h*(?:\\|\\h*:?-+:?\\h*)*+\\|?\\h*");
    private static final Pattern NUMBERED_TITLE = Pattern.compile("([1-9]\\d{0,5})\\.\\h+(.+)");
    private static final String TABLE_CELL_EDGE = "|";

    private final List<String> lines;
    private int next;

    private ReplyBlocks(List<String> lines) {
        this.lines = lines;
    }

    static List<ReplyBlock> in(String text) {
        return new ReplyBlocks(text.lines().toList()).all();
    }

    private List<ReplyBlock> all() {
        List<ReplyBlock> blocks = new ArrayList<>();
        while (next < lines.size()) {
            blocks.addAll(nextBlocks());
        }
        return blocks;
    }

    private List<ReplyBlock> nextBlocks() {
        Matcher fence = FENCE_OPENING.matcher(lines.get(next));
        if (fence.matches()) {
            return fenced(fence.group(1), fence.group(2));
        }
        if (isFrameTop(lines.get(next))) {
            return headingsIn(frame());
        }
        if (opensATable()) {
            return table();
        }
        return List.of(new ReplyBlock.Prose(lines.get(next++)));
    }

    private List<ReplyBlock> fenced(String fence, String language) {
        next++;
        List<String> body = linesWhile(line -> !closes(fence, line));
        next++;
        if (body.stream().anyMatch(ReplyBlocks::isFrameTop)) {
            return headingsIn(body);
        }
        return List.of(new ReplyBlock.Fenced(language, body));
    }

    private List<String> linesWhile(Predicate<String> continues) {
        int first = next;
        while (next < lines.size() && continues.test(lines.get(next))) {
            next++;
        }
        return lines.subList(first, next);
    }

    private static boolean closes(String fence, String line) {
        String stripped = line.strip();
        return stripped.length() >= fence.length() && stripped.chars().allMatch(character -> character == fence.charAt(0));
    }

    private static boolean isFrameTop(String line) {
        return line.strip().equals(HeadingFrame.TOP);
    }

    private List<String> frame() {
        int top = next++;
        linesWhile(ReplyBlocks::isFrameRow);
        if (next < lines.size() && isFrameBottom(lines.get(next))) {
            next++;
        }
        return lines.subList(top, next);
    }

    private static boolean isFrameRow(String line) {
        String stripped = line.strip();
        return stripped.length() > 1 && stripped.startsWith(HeadingFrame.SIDE) && stripped.endsWith(HeadingFrame.SIDE);
    }

    private static boolean isFrameBottom(String line) {
        return line.strip().equals(HeadingFrame.BOTTOM);
    }

    private static List<ReplyBlock> headingsIn(List<String> frameLines) {
        List<ReplyBlock> headings = new ArrayList<>();
        List<String> rows = new ArrayList<>();
        for (String line : frameLines) {
            if (isFrameRow(line)) {
                rows.add(line);
            } else if (isFrameBottom(line)) {
                headingFrom(rows).ifPresent(headings::add);
                rows.clear();
            }
        }
        return headings;
    }

    private static Optional<ReplyBlock> headingFrom(List<String> rows) {
        String title = rows.stream().map(ReplyBlocks::rowText).filter(text -> !text.isEmpty()).collect(Collectors.joining(" "));
        if (title.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ReplyBlock.Heading(topicHeadingTitled(title)));
    }

    private static String rowText(String row) {
        String stripped = row.strip();
        return stripped.substring(HeadingFrame.SIDE.length(), stripped.length() - HeadingFrame.SIDE.length()).strip();
    }

    private static TopicHeading topicHeadingTitled(String title) {
        Matcher numbered = NUMBERED_TITLE.matcher(title);
        return numbered.matches() ? new TopicHeading(Integer.valueOf(numbered.group(1)), numbered.group(2)) : new TopicHeading(null, title);
    }

    private boolean opensATable() {
        return isTableRow(lines.get(next)) && next + 1 < lines.size() && isTableDelimiterRow(lines.get(next + 1));
    }

    private static boolean isTableRow(String line) {
        return line.contains(TABLE_CELL_EDGE);
    }

    private static boolean isTableDelimiterRow(String line) {
        return isTableRow(line) && TABLE_DELIMITER_ROW.matcher(line).matches();
    }

    private List<ReplyBlock> table() {
        next += 2;
        linesWhile(ReplyBlocks::isTableRow);
        return List.of(new ReplyBlock.Table());
    }
}
