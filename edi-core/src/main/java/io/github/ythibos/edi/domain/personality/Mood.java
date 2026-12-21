package io.github.ythibos.edi.domain.personality;

import static io.github.ythibos.edi.domain.personality.MoodSigns.emoticons;
import static io.github.ythibos.edi.domain.personality.MoodSigns.marks;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public enum Mood {

    TEASING("teasing", "answer the joke or the tease in kind, wherever it fits best in the reply",
            emoticons(";)", ";-)", ";))", ";D", ";-D", ";P", ";p", ";-P").andFaces("😉😜😝")),
    LAUGHING("laughing", "share the laugh and play along",
            emoticons(":D", ":-D", "xD", "XD", ":))", ":-))").andFaces("😀😁😂😃😄😅😆🤣😹")),
    PLEASED("pleased", "answer in a warm tone",
            emoticons(":)", ":-)", ":o)", ":O)", ":-o)", "^^", "^_^").andFaces("😇😊🙂☺😌")),
    CHEEKY("cheeky", "give a dry comeback to the mock provocation",
            emoticons(":P", ":-P")),
    AFFECTIONATE("affectionate", "accept the appreciation warmly and return it briefly",
            emoticons("<3").andFaces("😍😘🥰💖")),
    LET_DOWN("let down", "acknowledge the let-down warmly, and joke only along with the captain, never at a failure",
            emoticons(":(", ":-(", ":((").andFaces("😞😟🙁☹")),
    SAD("sad", "acknowledge it, with no joke unless the captain jokes",
            emoticons(":'(", "T_T", ";_;").andFaces("😢😭")),
    SCEPTICAL("sceptical", "answer the doubt with evidence",
            emoticons(":/", ":-/", ":\\", ":-\\", ":S").andFaces("😕🤔🤨")),
    UNIMPRESSED("unimpressed", "give one dry, self-aware line, then the answer",
            emoticons(":|", ":-|", "-_-").andFaces("😐😑😒🙄")),
    SURPRISED("surprised", "confirm or explain what surprised the captain",
            emoticons(":O", ":-O", ":o", "O_O", "o_O", "O_o", "o_o").andFaces("😮😲😳")),
    ANNOYED("annoyed", "take it seriously: plain, and quick to the fix",
            emoticons(">:(", ">_<", ">.<").andFaces("😠😡😤")),
    SHRUGGING("shrugging", "keep it light, and offer a call",
            emoticons("¯\\_(ツ)_/¯")),
    JOKING("joking", "answer the joke in kind at every humour level, as long as it deserves, wherever it fits best:"
            + " first, woven in, at the end or at several points as the humour level allows",
            marks("/joke", "/j", "/jk")),
    SARCASTIC("sarcastic", "the words mean their opposite, so answer what is meant",
            marks("/s"));

    private final String word;
    private final String howToAnswer;
    private final MoodSigns signs;

    Mood(String word, String howToAnswer, MoodSigns signs) {
        this.word = word;
        this.howToAnswer = howToAnswer;
        this.signs = signs;
    }

    public String word() {
        return word;
    }

    public String howToAnswer() {
        return howToAnswer;
    }

    public List<String> signs() {
        return signs.written();
    }

    public static Mood named(String written) {
        return Arrays.stream(values())
                .filter(mood -> mood.word.equalsIgnoreCase(written.strip()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(written + " is not a mood; the moods are " + listed() + "."));
    }

    private static String listed() {
        return Arrays.stream(values()).map(Mood::word).collect(Collectors.joining(", "));
    }

    static boolean isAnEmoticon(String word) {
        return Arrays.stream(values()).anyMatch(mood -> mood.signs.isEmoticon(word));
    }

    public static Optional<Mood> readFrom(String message) {
        List<Mood> signedInOrder = TheCaptainsWords.in(message).stream().flatMap(word -> signedBy(word).stream()).toList();
        return lastOf(signedInOrder.stream().filter(Mood::isMarked).toList()).or(() -> lastOf(signedInOrder));
    }

    private static Optional<Mood> signedBy(TypedWord word) {
        return signedAsTyped(word).or(() -> signedAsTyped(word.withoutClosingBracket()));
    }

    private static Optional<Mood> signedAsTyped(TypedWord word) {
        return Arrays.stream(values()).filter(mood -> mood.signs.areReadIn(word)).findFirst();
    }

    private boolean isMarked() {
        return signs.areMarks();
    }

    private static Optional<Mood> lastOf(List<Mood> moods) {
        return moods.isEmpty() ? Optional.empty() : Optional.of(moods.getLast());
    }
}
