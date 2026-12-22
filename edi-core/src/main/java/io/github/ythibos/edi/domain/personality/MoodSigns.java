package io.github.ythibos.edi.domain.personality;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

record MoodSigns(List<String> emoticons, List<Integer> faces, List<String> marks) {

    private static final String CLOSING_PUNCTUATION = ".,!?";
    private static final Pattern ENCLOSING_BRACKETS = Pattern.compile("(?:^\\()|(?:\\)$)");
    private static final String SLASH = "/";

    static MoodSigns emoticons(String... emoticons) {
        return new MoodSigns(List.of(emoticons), List.of(), List.of());
    }

    static MoodSigns marks(String... marks) {
        return new MoodSigns(List.of(), List.of(), List.of(marks));
    }

    MoodSigns andFaces(String faces) {
        return new MoodSigns(emoticons, faces.codePoints().boxed().toList(), marks);
    }

    boolean areMarks() {
        return !marks.isEmpty();
    }

    List<String> written() {
        return Stream.of(emoticons.stream(), faces.stream().map(Character::toString), marks.stream()).flatMap(signs -> signs).toList();
    }

    boolean areReadIn(TypedWord word) {
        return isEmoticon(word.text()) || isMark(word) || holdsAFace(word.text());
    }

    boolean isEmoticon(String word) {
        return emoticons.contains(withoutClosingPunctuation(word));
    }

    private boolean isMark(TypedWord word) {
        String mark = withoutClosingPunctuation(word.text());
        return (word.opensOrEndsItsLine() || isInBrackets(mark)) && marks.contains(withoutBrackets(mark));
    }

    private boolean holdsAFace(String word) {
        return !word.contains(SLASH) && word.codePoints().anyMatch(faces::contains);
    }

    private static String withoutClosingPunctuation(String word) {
        int end = word.length();
        while (end > 0 && CLOSING_PUNCTUATION.indexOf(word.charAt(end - 1)) >= 0) {
            end--;
        }
        return word.substring(0, end);
    }

    private static boolean isInBrackets(String mark) {
        return ENCLOSING_BRACKETS.matcher(mark).find();
    }

    private static String withoutBrackets(String mark) {
        return ENCLOSING_BRACKETS.matcher(mark).replaceAll("");
    }
}
