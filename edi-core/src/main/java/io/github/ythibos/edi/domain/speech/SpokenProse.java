package io.github.ythibos.edi.domain.speech;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class SpokenProse {

    private static final String LINK_ON_SCREEN = "the link on screen";
    private static final String PATH_ON_SCREEN = "the path on screen";
    private static final String NAME_ON_SCREEN = "the name on screen";

    private static final Pattern LINE_MARKS = Pattern.compile("^\\h*(?:>\\h*)*+(?:#{1,6}\\h+|(?:[-*+•]|\\d{1,3}[.)])\\h+(?:\\[[ xX]]\\h+)?)?");
    private static final Pattern LINK = Pattern.compile("!?\\[([^\\]]*)]\\([^)\\s]*(?:\\h+\"[^\"]*\")?\\)");
    private static final Pattern INLINE_CODE = Pattern.compile("(`++)(.+?)\\1");
    private static final Pattern ADDRESS = Pattern.compile("<?\\b(?:https?|ftp)://[^\\s<>]*[^\\s<>.,;:!?'\"’”)\\]]>?");
    private static final String PLAIN_WORD = "(?:\\p{L}[\\p{L}\\p{N}]*(?:[-'’][\\p{L}\\p{N}]+)*+|\\p{N}+(?:[.,]\\p{N}+)*+)";
    private static final Pattern PLAIN_WORDS = Pattern.compile(PLAIN_WORD + "(?: " + PLAIN_WORD + "){0,2}");
    private static final String PATH_SEGMENT = "(?:\\.{0,3}[\\w@+-]+(?:\\.[\\w@+-]+)*+|\\.{1,3})";
    private static final Pattern PATH = Pattern.compile("(?<![\\w./\\\\~-])(?:~|[A-Za-z]:)?[/\\\\]?" + PATH_SEGMENT + "(?:[/\\\\]" + PATH_SEGMENT + ")*+[/\\\\]?");
    private static final Pattern PATH_FROM_A_ROOT = Pattern.compile("(?:~|\\.{1,2}|[A-Za-z]:)?[/\\\\].*");
    private static final Pattern FILE_NAME = Pattern.compile(".*(?:\\.\\p{Alpha}\\w{0,5}|[/\\\\]\\.\\p{Alpha}[\\w.-]*)");
    private static final Pattern EMPHASIS = Pattern.compile("(?<![\\p{L}\\p{N}])(\\*\\*|__|~~|\\*|_)(?=\\S)(.+?)(?<=\\S)\\1(?![\\p{L}\\p{N}])");
    private static final String FACE = "(?:[:;=][-^']?[()DPpOo/\\\\|\\]\\[*]+|[:;][-^']?3|\\^_*\\^)";
    private static final String HEART = "<3";
    private static final String STANDING_ALONE = "(?![\\p{L}\\p{N}])";
    private static final String END_OF_A_SENTENCE = "[.,;:!?](?=\\s|$)";
    private static final Pattern EMOTICON = Pattern.compile("(?<![\\p{L}\\p{N}:])(?:" + FACE + "|" + HEART
            + "(?=\\h*+(?:$|" + END_OF_A_SENTENCE + "|(?:" + HEART + "|" + FACE + ")" + STANDING_ALONE + "|\\p{IsExtended_Pictographic})))" + STANDING_ALONE);
    private static final Pattern NOT_SAID = Pattern.compile("[^\\p{L}\\p{N}\\s.,;:!?'’\"“”()%£$€&/-]");
    private static final Pattern SPACE_BEFORE_A_MARK = Pattern.compile("\\s+([.,;:!?]+)(?=\\s|$|[\"'’”)])");
    private static final Pattern SENTENCE_OR_CLAUSE_END = Pattern.compile(".*[.!?:;,][\"'’”)]*");

    private SpokenProse() {
    }

    static Optional<String> of(String line) {
        String text = withoutLineMarks(line);
        text = linksAsTheirText(text);
        text = inlineCodeRead(text);
        text = addressesNamed(text);
        text = pathsNamed(text);
        text = withoutEmphasis(text);
        text = withoutEmoticons(text);
        text = withoutWhatIsNotSaid(text);
        return asSentence(text);
    }

    private static String withoutLineMarks(String line) {
        return LINE_MARKS.matcher(line).replaceFirst("");
    }

    private static String linksAsTheirText(String text) {
        return LINK.matcher(text).replaceAll("$1");
    }

    private static String inlineCodeRead(String text) {
        return INLINE_CODE.matcher(text).replaceAll(code -> Matcher.quoteReplacement(codeRead(code.group(2).strip())));
    }

    private static String codeRead(String code) {
        if (ADDRESS.matcher(code).matches()) {
            return LINK_ON_SCREEN;
        }
        if (isPath(code)) {
            return PATH_ON_SCREEN;
        }
        return PLAIN_WORDS.matcher(code).matches() ? code : NAME_ON_SCREEN;
    }

    private static boolean isPath(String candidate) {
        return holdsASeparator(candidate) && candidate.codePoints().anyMatch(Character::isLetter)
                && (PATH_FROM_A_ROOT.matcher(candidate).matches() || separatorsIn(candidate) >= 2 || FILE_NAME.matcher(candidate).matches());
    }

    private static boolean holdsASeparator(String candidate) {
        return separatorsIn(candidate) > 0;
    }

    private static long separatorsIn(String candidate) {
        return candidate.chars().filter(character -> character == '/' || character == '\\').count();
    }

    private static String addressesNamed(String text) {
        return ADDRESS.matcher(text).replaceAll(LINK_ON_SCREEN);
    }

    private static String pathsNamed(String text) {
        return PATH.matcher(text).replaceAll(candidate -> Matcher.quoteReplacement(isPath(candidate.group()) ? PATH_ON_SCREEN : candidate.group()));
    }

    private static String withoutEmphasis(String text) {
        return EMPHASIS.matcher(text).replaceAll("$2");
    }

    private static String withoutEmoticons(String text) {
        return EMOTICON.matcher(text).replaceAll("");
    }

    private static String withoutWhatIsNotSaid(String text) {
        return NOT_SAID.matcher(text).replaceAll(" ");
    }

    private static Optional<String> asSentence(String text) {
        String tidied = SPACE_BEFORE_A_MARK.matcher(text.replaceAll("\\s+", " ")).replaceAll("$1").strip();
        if (tidied.codePoints().noneMatch(Character::isLetterOrDigit)) {
            return Optional.empty();
        }
        return Optional.of(SENTENCE_OR_CLAUSE_END.matcher(tidied).matches() ? tidied : tidied + ".");
    }
}
