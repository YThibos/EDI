package io.github.ythibos.edi.speech.espeak;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import io.github.ythibos.edi.speech.PythonText;
import io.github.ythibos.edi.speech.espeak.LinePart.Chunk;
import io.github.ythibos.edi.speech.espeak.LinePart.Mark;

final class Punctuation {

    private static final String MARKS_BUT_DECIMAL_SEPARATORS = ";:!?\u00A1\u00BF\u2014\u2026\"\u00AB\u00BB\u201C\u201D(){}[]";
    private static final String INLINE_MARKS = "\"\u00AB\u00BB\u201C\u201D\u2018\u2019\u201E\u2039\u203A()[]{}";
    private static final String WORD_SEPARATOR = " ";
    private static final Pattern MARK_RUNS = Pattern.compile("(" + PythonText.SPACE + "*(?:" + classOf(MARKS_BUT_DECIMAL_SEPARATORS)
            + "|(?<![0-9])[,.]|[,.](?![0-9]))+" + PythonText.SPACE + "*)+");
    private static final Pattern SPACES = Pattern.compile(PythonText.SPACE);

    private Punctuation() {
    }

    static PunctuatedLines preserved(List<String> lines) {
        List<String> chunks = new ArrayList<>();
        List<List<LinePart>> punctuated = new ArrayList<>();
        for (String line : lines) {
            punctuated.add(partsOf(line, chunks));
        }
        return new PunctuatedLines(chunks, punctuated);
    }

    static List<List<Integer>> inlineGroups(List<List<LinePart>> lines) {
        List<List<Integer>> groups = new ArrayList<>();
        for (List<LinePart> parts : lines) {
            groups.addAll(inlineGroupsOf(parts));
        }
        return groups;
    }

    static List<String> restored(List<String> phonemised, List<List<LinePart>> lines, List<ChunksInContext> context) {
        Map<Integer, String> inContext = phonemisedInContext(phonemised, lines, context);
        return lines.stream().map(line -> punctuated(line, phonemised, inContext)).toList();
    }

    static boolean isInline(String mark) {
        String marks = SPACES.matcher(mark).replaceAll("");
        return !marks.isEmpty() && marks.chars().allMatch(character -> INLINE_MARKS.indexOf(character) >= 0);
    }

    private static String classOf(String marks) {
        return marks.chars().mapToObj(Punctuation::escapedInClass).collect(Collectors.joining("", "[", "]"));
    }

    private static String escapedInClass(int mark) {
        String character = Character.toString(mark);
        return "\\[]^-&".contains(character) ? "\\" + character : character;
    }

    private static List<LinePart> partsOf(String line, List<String> chunks) {
        List<LinePart> parts = new ArrayList<>();
        Matcher marks = MARK_RUNS.matcher(line);
        int cursor = 0;
        while (marks.find()) {
            addChunk(line.substring(cursor, marks.start()), parts, chunks);
            parts.add(new Mark(marks.group()));
            cursor = marks.end();
        }
        addChunk(line.substring(cursor), parts, chunks);
        return parts;
    }

    private static void addChunk(String text, List<LinePart> parts, List<String> chunks) {
        if (!text.isEmpty()) {
            parts.add(new Chunk(chunks.size()));
            chunks.add(text);
        }
    }

    private static List<List<Integer>> inlineGroupsOf(List<LinePart> parts) {
        List<List<Integer>> groups = new ArrayList<>();
        List<Integer> group = new ArrayList<>();
        for (int position = 0; position < parts.size(); position++) {
            if (!(parts.get(position) instanceof Chunk(int index))) {
                continue;
            }
            if (continuesInline(parts, position, group)) {
                group.add(index);
            } else {
                keepIfJoined(group, groups);
                group = new ArrayList<>(List.of(index));
            }
        }
        keepIfJoined(group, groups);
        return groups;
    }

    private static boolean continuesInline(List<LinePart> parts, int position, List<Integer> group) {
        return !group.isEmpty() && position >= 2
                && parts.get(position - 2) instanceof Chunk(int previous) && previous == group.getLast()
                && parts.get(position - 1) instanceof Mark(String between) && isInline(between);
    }

    private static void keepIfJoined(List<Integer> group, List<List<Integer>> groups) {
        if (group.size() > 1) {
            groups.add(group);
        }
    }

    private static Map<Integer, String> phonemisedInContext(List<String> phonemised, List<List<LinePart>> lines, List<ChunksInContext> context) {
        Map<Integer, Position> positions = positionsOf(lines);
        Map<Integer, String> inContext = new HashMap<>();
        for (ChunksInContext chunks : context) {
            if (sideBySide(chunks.group(), positions, lines)) {
                split(phonemised, chunks).ifPresent(parts -> {
                    for (int at = 0; at < parts.size(); at++) {
                        inContext.put(chunks.group().get(at), parts.get(at));
                    }
                });
            }
        }
        return inContext;
    }

    private static Map<Integer, Position> positionsOf(List<List<LinePart>> lines) {
        Map<Integer, Position> positions = new HashMap<>();
        for (int line = 0; line < lines.size(); line++) {
            List<LinePart> parts = lines.get(line);
            for (int at = 0; at < parts.size(); at++) {
                if (parts.get(at) instanceof Chunk(int index)) {
                    positions.put(index, new Position(line, at));
                }
            }
        }
        return positions;
    }

    private static boolean sideBySide(List<Integer> group, Map<Integer, Position> positions, List<List<LinePart>> lines) {
        List<Position> places = group.stream().map(positions::get).toList();
        if (places.contains(null)) {
            return false;
        }
        for (int at = 1; at < places.size(); at++) {
            Position first = places.get(at - 1);
            if (!places.get(at).equals(new Position(first.line(), first.part() + 2))
                    || !(lines.get(first.line()).get(first.part() + 1) instanceof Mark(String between) && isInline(between))) {
                return false;
            }
        }
        return true;
    }

    private static Optional<List<String>> split(List<String> phonemised, ChunksInContext chunks) {
        List<Integer> counts = chunks.group().stream().map(chunk -> wordsOf(phonemised.get(chunk)).size()).toList();
        int total = counts.stream().mapToInt(Integer::intValue).sum();
        if (counts.contains(0) || wordsOf(chunks.phonemes()).size() != total) {
            return Optional.empty();
        }
        return Optional.of(cutAtChunkStarts(chunks.phonemes(), starts(counts)));
    }

    private static List<String> wordsOf(String text) {
        return List.of(text.split(WORD_SEPARATOR, -1)).stream().filter(word -> !word.isEmpty()).toList();
    }

    private static Set<Integer> starts(List<Integer> counts) {
        Set<Integer> starts = new TreeSet<>();
        int sum = 0;
        for (int count : counts.subList(0, counts.size() - 1)) {
            sum += count;
            starts.add(sum);
        }
        return starts;
    }

    private static List<String> cutAtChunkStarts(String phonemes, Set<Integer> starts) {
        String[] pieces = phonemes.split(WORD_SEPARATOR, -1);
        List<Integer> cuts = new ArrayList<>(List.of(0));
        int words = 0;
        for (int at = 0; at < pieces.length; at++) {
            if (!pieces[at].isEmpty()) {
                if (starts.contains(words)) {
                    cuts.add(at);
                }
                words++;
            }
        }
        cuts.add(pieces.length);
        List<String> parts = new ArrayList<>();
        for (int at = 1; at < cuts.size(); at++) {
            parts.add(String.join(WORD_SEPARATOR, List.of(pieces).subList(cuts.get(at - 1), cuts.get(at))));
        }
        return parts;
    }

    private static String punctuated(List<LinePart> line, List<String> phonemised, Map<Integer, String> inContext) {
        StringBuilder punctuated = new StringBuilder();
        String lastMark = null;
        for (LinePart part : line) {
            switch (part) {
                case Mark(String mark) -> {
                    if (punctuated.toString().endsWith(WORD_SEPARATOR)) {
                        punctuated.setLength(punctuated.length() - WORD_SEPARATOR.length());
                    }
                    punctuated.append(mark);
                    lastMark = mark;
                }
                case Chunk(int index) -> {
                    String chunk = inContext.getOrDefault(index, phonemised.get(index));
                    if (!chunk.isEmpty()) {
                        punctuated.append(chunk);
                        lastMark = null;
                    }
                }
            }
        }
        if (lastMark != null && !lastMark.endsWith(WORD_SEPARATOR)) {
            punctuated.append(WORD_SEPARATOR);
        }
        return punctuated.toString();
    }

    private record Position(int line, int part) {
    }
}
