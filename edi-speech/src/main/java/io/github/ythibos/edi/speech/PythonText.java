package io.github.ythibos.edi.speech;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

public final class PythonText {

    public static final String SPACE = "(?U:[\\s\\x1C-\\x1F])";

    private static final Pattern SPACES = Pattern.compile(SPACE + "+");

    private PythonText() {
    }

    public static boolean isSpace(int character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character) || character == '\u0085';
    }

    public static String strip(String text) {
        return rstrip(lstrip(text));
    }

    public static String strip(String text, String characters) {
        int start = 0;
        int end = text.length();
        while (start < end && characters.indexOf(text.charAt(start)) >= 0) {
            start++;
        }
        while (end > start && characters.indexOf(text.charAt(end - 1)) >= 0) {
            end--;
        }
        return text.substring(start, end);
    }

    public static String rstrip(String text) {
        int end = text.length();
        while (end > 0 && isSpace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }

    public static List<String> split(String text) {
        return Arrays.stream(SPACES.split(text)).filter(word -> !word.isEmpty()).toList();
    }

    private static String lstrip(String text) {
        int start = 0;
        while (start < text.length() && isSpace(text.charAt(start))) {
            start++;
        }
        return text.substring(start);
    }
}
