package io.github.ythibos.edi.domain.guard;

import java.util.List;

public record ShellWord(String text, String pattern, List<ShellCommand> substitutions, Redirection redirection, boolean ansiCQuoted) {

    static final ShellWord NONE = new ShellWord("", "", List.of(), Redirection.NONE, false);

    private static final String OPEN_EXPANSIONS = "$*?[{(";
    private static final String ARITHMETIC = "$((";
    private static final String REPLACEMENT_MARK = "{}";
    private static final char ESCAPE = '\\';

    public ShellWord {
        substitutions = List.copyOf(substitutions);
    }

    public boolean isSubstituted() {
        return !substitutions.isEmpty();
    }

    public boolean isLiteral() {
        return !isSubstituted() && !ansiCQuoted && !text.contains(ARITHMETIC) && !holdsAnOpenExpansion(pattern);
    }

    boolean isFilledInByTheShell() {
        return isSubstituted() || text.contains(ARITHMETIC) || holdsAnOpenExpansion(pattern.replace(REPLACEMENT_MARK, ""));
    }

    boolean spreadsOverMoreWords() {
        return BraceExpansion.spreads(pattern);
    }

    private static boolean holdsAnOpenExpansion(String pattern) {
        for (int at = 0; at < pattern.length(); at++) {
            char character = pattern.charAt(at);
            if (character == ESCAPE) {
                at++;
            } else if (OPEN_EXPANSIONS.indexOf(character) >= 0) {
                return true;
            }
        }
        return false;
    }

    public boolean redirectionTarget() {
        return redirection.redirects();
    }

    public boolean writtenTo() {
        return redirection.writesAFile();
    }
}
