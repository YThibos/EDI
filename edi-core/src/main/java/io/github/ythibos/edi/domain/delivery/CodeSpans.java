package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;

final class CodeSpans {

    private static final char BACKTICK = '`';
    private static final int NONE = -1;

    private CodeSpans() {
    }

    static String around(String code) {
        int longestRun = longestRunOfBackticksIn(code);
        String fence = String.valueOf(BACKTICK).repeat(longestRun + 1);
        String padding = longestRun == 0 ? "" : " ";
        return fence + padding + code + padding + fence;
    }

    static String removedFrom(String text) {
        return replacedIn(text, " ");
    }

    static List<String> contentsIn(String text) {
        List<String> contents = new ArrayList<>();
        int opening = text.indexOf(BACKTICK);
        while (opening != NONE) {
            int ticks = runOfBackticksAt(text, opening);
            int closing = closingRunOf(text, opening + ticks, ticks);
            if (closing == NONE) {
                break;
            }
            contents.add(text.substring(opening + ticks, closing).strip());
            opening = text.indexOf(BACKTICK, closing + ticks);
        }
        return contents;
    }

    static String replacedIn(String text, String replacement) {
        StringBuilder prose = new StringBuilder();
        int at = 0;
        int opening = text.indexOf(BACKTICK);
        while (opening != NONE) {
            int ticks = runOfBackticksAt(text, opening);
            int closing = closingRunOf(text, opening + ticks, ticks);
            if (closing == NONE) {
                break;
            }
            prose.append(text, at, opening).append(replacement);
            at = closing + ticks;
            opening = text.indexOf(BACKTICK, at);
        }
        return prose.append(text, at, text.length()).toString();
    }

    private static int longestRunOfBackticksIn(String code) {
        int longest = 0;
        int at = code.indexOf(BACKTICK);
        while (at != NONE) {
            int run = runOfBackticksAt(code, at);
            longest = Math.max(longest, run);
            at = code.indexOf(BACKTICK, at + run);
        }
        return longest;
    }

    static int runOfBackticksAt(String text, int start) {
        int end = start;
        while (end < text.length() && text.charAt(end) == BACKTICK) {
            end++;
        }
        return end - start;
    }

    static int closingRunOf(String text, int from, int ticks) {
        int at = text.indexOf(BACKTICK, from);
        while (at != NONE) {
            int run = runOfBackticksAt(text, at);
            if (run == ticks) {
                return at;
            }
            at = text.indexOf(BACKTICK, at + run);
        }
        return NONE;
    }
}
