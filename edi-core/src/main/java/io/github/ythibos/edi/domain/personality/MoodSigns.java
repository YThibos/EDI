package io.github.ythibos.edi.domain.personality;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

record MoodSigns(List<String> emoticons, List<Integer> faces, List<String> marks) {

    private static final Pattern CLOSING_PUNCTUATION = Pattern.compile("[.,!?]+$");
    private static final Pattern ENCLOSING_BRACKETS = Pattern.compile("^\\(|\\)$");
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

    boolean areReadIn(String word) {
        return isEmoticon(word) || isMark(word) || holdsAFace(word);
    }

    List<String> written() {
        return Stream.of(emoticons.stream(), faces.stream().map(Character::toString), marks.stream()).flatMap(signs -> signs).toList();
    }

    private boolean isEmoticon(String word) {
        return emoticons.contains(withoutClosingPunctuation(word));
    }

    private boolean isMark(String word) {
        return marks.contains(ENCLOSING_BRACKETS.matcher(withoutClosingPunctuation(word)).replaceAll(""));
    }

    private boolean holdsAFace(String word) {
        return !word.contains(SLASH) && word.codePoints().anyMatch(faces::contains);
    }

    private static String withoutClosingPunctuation(String word) {
        return CLOSING_PUNCTUATION.matcher(word).replaceAll("");
    }
}
