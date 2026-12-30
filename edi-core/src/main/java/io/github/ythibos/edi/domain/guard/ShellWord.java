package io.github.ythibos.edi.domain.guard;

import java.util.List;

public record ShellWord(String text, String pattern, List<ShellCommand> substitutions, Redirection redirection, boolean ansiCQuoted,
        boolean splitByTheShell) {

    static final ShellWord NONE = new ShellWord("", "", List.of(), Redirection.NONE, false, false);

    private static final String OPEN_EXPANSIONS = "$*?[{(";
    private static final String ARITHMETIC = "$((";
    private static final String REPLACEMENT_MARK = "{}";
    private static final int MOST_WORDS = 1000;
    private static final char ESCAPE = '\\';

    public ShellWord {
        substitutions = List.copyOf(substitutions);
    }

    public boolean isSubstituted() {
        return !substitutions.isEmpty();
    }

    public boolean isLiteral() {
        return !isSubstituted() && !ansiCQuoted && !text.contains(ARITHMETIC) && !holdsAnOpenExpansion(false);
    }

    boolean isFilledInByTheShell() {
        return isSubstituted() || text.contains(ARITHMETIC) || holdsAnOpenExpansion(true);
    }

    private boolean holdsAnOpenExpansion(boolean besidesTheReplacementMark) {
        for (int at = 0; at < pattern.length(); at++) {
            char character = pattern.charAt(at);
            if (character == ESCAPE || besidesTheReplacementMark && pattern.startsWith(REPLACEMENT_MARK, at)) {
                at++;
            } else if (OPEN_EXPANSIONS.indexOf(character) >= 0) {
                return true;
            }
        }
        return false;
    }

    List<ShellWord> spreadByItsBraces() {
        List<String> patterns = redirectionTarget() ? List.of(pattern) : BraceExpansion.of(pattern, MOST_WORDS);
        if (patterns.size() == 1) {
            return List.of(this);
        }
        if (patterns.contains("")) {
            throw new UntraceablePaths("its braces make an empty word, which bash drops and zsh keeps");
        }
        return patterns.stream().map(this::spreadAs).toList();
    }

    private ShellWord spreadAs(String spread) {
        return new ShellWord(withoutEscapes(spread), spread, substitutions, redirection, ansiCQuoted, splitByTheShell);
    }

    private static String withoutEscapes(String pattern) {
        StringBuilder text = new StringBuilder();
        for (int at = 0; at < pattern.length(); at++) {
            boolean escapes = pattern.charAt(at) == ESCAPE && at + 1 < pattern.length();
            text.append(pattern.charAt(escapes ? ++at : at));
        }
        return text.toString();
    }

    public boolean redirectionTarget() {
        return redirection.redirects();
    }

    public boolean writtenTo() {
        return redirection.writesAFile();
    }
}
