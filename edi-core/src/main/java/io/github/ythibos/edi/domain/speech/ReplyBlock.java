package io.github.ythibos.edi.domain.speech;

import java.lang.Character.UnicodeBlock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.reply.TopicHeading;

sealed interface ReplyBlock {

    String CODE_ON_SCREEN = "The code is on screen.";
    String DIFF_ON_SCREEN = "The diff is on screen.";
    String TABLE_ON_SCREEN = "The table is on screen.";

    static boolean namesWhatIsOnScreen(String sentence) {
        return Set.of(CODE_ON_SCREEN, DIFF_ON_SCREEN, TABLE_ON_SCREEN).contains(sentence);
    }

    Optional<String> spoken();

    record Prose(String line) implements ReplyBlock {

        @Override
        public Optional<String> spoken() {
            return SpokenProse.of(line);
        }
    }

    record Heading(TopicHeading heading) implements ReplyBlock {

        @Override
        public Optional<String> spoken() {
            return SpokenProse.of(inSentenceCase(heading.title()));
        }

        private static String inSentenceCase(String title) {
            String lowered = title.toLowerCase(Locale.ROOT);
            return lowered.substring(0, 1).toUpperCase(Locale.ROOT) + lowered.substring(1);
        }
    }

    record Table() implements ReplyBlock {

        @Override
        public Optional<String> spoken() {
            return Optional.of(TABLE_ON_SCREEN);
        }
    }

    record Fenced(String language, List<String> lines) implements ReplyBlock {

        private static final Set<String> DIFF_LANGUAGES = Set.of("diff", "patch");
        private static final int MOST_VISIBLE_CHARACTERS_PER_LETTER_IN_CODE = 4;
        private static final Pattern DIFF_LINE = Pattern.compile("^(@@ .* @@|diff --git ).*");

        public Fenced {
            lines = List.copyOf(lines);
        }

        @Override
        public Optional<String> spoken() {
            if (isDrawing()) {
                return Optional.empty();
            }
            return Optional.of(isDiff() ? DIFF_ON_SCREEN : CODE_ON_SCREEN);
        }

        private boolean isDrawing() {
            return lines.stream().anyMatch(Fenced::holdsADrawingCharacter) || isMostlyMarks();
        }

        private static boolean holdsADrawingCharacter(String line) {
            return line.codePoints().anyMatch(Fenced::isDrawingCharacter);
        }

        private static boolean isDrawingCharacter(int character) {
            UnicodeBlock block = UnicodeBlock.of(character);
            return block == UnicodeBlock.BOX_DRAWING || block == UnicodeBlock.BLOCK_ELEMENTS;
        }

        private boolean isMostlyMarks() {
            long visible = lines.stream().flatMapToInt(String::codePoints).filter(character -> !Character.isWhitespace(character)).count();
            long lettersAndDigits = lines.stream().flatMapToInt(String::codePoints).filter(Character::isLetterOrDigit).count();
            return lettersAndDigits == 0 || visible > lettersAndDigits * MOST_VISIBLE_CHARACTERS_PER_LETTER_IN_CODE;
        }

        private boolean isDiff() {
            return DIFF_LANGUAGES.contains(language) || lines.stream().anyMatch(line -> DIFF_LINE.matcher(line).matches());
        }
    }
}
