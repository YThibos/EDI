package io.github.ythibos.edi.domain.speech;

import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.partitioningBy;

import java.util.List;
import java.util.Locale;
import java.util.Map;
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
        private static final Set<String> PLAIN_TEXT_LANGUAGES = Set.of("", "text", "txt", "plain", "plaintext");
        private static final Pattern DIFF_LINE = Pattern.compile("^(@@ .* @@|diff --git ).*");
        private static final Pattern BRACKETS_AND_STATEMENT_PUNCTUATION = Pattern.compile("[{}\\[\\]();,]");

        public Fenced {
            lines = List.copyOf(lines);
        }

        @Override
        public Optional<String> spoken() {
            if (isDiff()) {
                return Optional.of(DIFF_ON_SCREEN);
            }
            if (isDrawing()) {
                return Optional.empty();
            }
            return Optional.of(CODE_ON_SCREEN);
        }

        private boolean isDiff() {
            return DIFF_LANGUAGES.contains(language) || lines.stream().anyMatch(line -> DIFF_LINE.matcher(line).matches());
        }

        private boolean isDrawing() {
            return isPlainText() && (lines.stream().noneMatch(Fenced::holdsALetterOrDigit) || isMostlyDrawingLines());
        }

        private boolean isPlainText() {
            return PLAIN_TEXT_LANGUAGES.contains(language);
        }

        private static boolean holdsALetterOrDigit(String line) {
            return line.codePoints().anyMatch(Character::isLetterOrDigit);
        }

        private boolean isMostlyDrawingLines() {
            Map<Boolean, Long> linesByMostlyWords = lines.stream()
                    .map(Fenced::withoutBracketsAndStatementPunctuation)
                    .filter(not(String::isBlank))
                    .collect(partitioningBy(Fenced::isMostlyWords, counting()));
            return linesByMostlyWords.get(false) > linesByMostlyWords.get(true);
        }

        private static String withoutBracketsAndStatementPunctuation(String line) {
            return BRACKETS_AND_STATEMENT_PUNCTUATION.matcher(line).replaceAll("");
        }

        private static boolean isMostlyWords(String line) {
            long lettersAndDigits = line.codePoints().filter(Character::isLetterOrDigit).count();
            long marks = line.codePoints().filter(character -> !Character.isWhitespace(character) && !Character.isLetterOrDigit(character)).count();
            return lettersAndDigits >= marks;
        }
    }
}
