package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record ShellWord(String text, String pattern, List<ShellCommand> substitutions, Redirection redirection, boolean ansiCQuoted,
        boolean splitByTheShell, boolean quotedBesideAName) {

    static final ShellWord NONE = new ShellWord("", "", List.of(), Redirection.NONE, false, false, false);

    static final char DROPPED_DOLLAR = '\u0001';
    private static final String OPEN_EXPANSIONS = "$*?[{(" + DROPPED_DOLLAR;
    private static final String PARAMETER_OPENING = "${";
    private static final String OPEN_GLOBS = "*?[{(";
    private static final String ARITHMETIC = "$((";
    private static final String REPLACEMENT_MARK = "{}";
    private static final int MOST_WORDS = 1000;
    private static final char ESCAPE = '\\';
    private static final String PLAIN_AFTER_A_VARIABLE = "/.-+,=$";
    private static final Pattern VARIABLE_READ = Pattern.compile("\\$(?:\\{(\\w+)\\}|(\\w+))");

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
        return holdsAnOpenExpansionIn(pattern, besidesTheReplacementMark);
    }

    private static boolean holdsAnOpenExpansionIn(String pattern, boolean besidesTheReplacementMark) {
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

    ShellWord readingVariables(Map<String, String> values) {
        String read = patternWithVariablesRead(name -> Optional.ofNullable(values.get(name)));
        if (quotedBesideAName || read.equals(pattern)) {
            return this;
        }
        ShellWord readWord = new ShellWord(withoutEscapes(read), read, substitutions, redirection, ansiCQuoted, splitByTheShell, false);
        return readWord.isFilledInByTheShell() ? readWord : readWord.notSplitByTheShell();
    }

    boolean readsOnlyVariables() {
        String left = patternWithVariablesRead(_ -> Optional.of(""));
        return !isSubstituted() && !ansiCQuoted && !text.contains(ARITHMETIC) && !holdsAnOpenExpansionIn(left, false);
    }

    private String patternWithVariablesRead(Function<String, Optional<String>> values) {
        StringBuilder read = new StringBuilder();
        int at = 0;
        while (at < pattern.length()) {
            Matcher variable = VARIABLE_READ.matcher(pattern).region(at, pattern.length());
            if (pattern.charAt(at) == ESCAPE && at + 1 < pattern.length()) {
                read.append(pattern, at, at + 2);
                at += 2;
            } else if (variable.lookingAt() && values.apply(nameRead(variable)).isPresent() && endsBeforeAPlainCharacter(variable.end())) {
                read.append(values.apply(nameRead(variable)).get());
                at = variable.end();
            } else {
                read.append(pattern.charAt(at++));
            }
        }
        return read.toString();
    }

    private boolean endsBeforeAPlainCharacter(int end) {
        return end == pattern.length() || PLAIN_AFTER_A_VARIABLE.indexOf(pattern.charAt(end)) >= 0;
    }

    private static String nameRead(MatchResult read) {
        return read.group(1) != null ? read.group(1) : read.group(2);
    }

    private ShellWord notSplitByTheShell() {
        return new ShellWord(text, pattern, substitutions, redirection, ansiCQuoted, false, quotedBesideAName);
    }

    boolean startsWithAnOpenExpansion() {
        return isSubstituted() || !pattern.isEmpty() && !pattern.equals(REPLACEMENT_MARK) && OPEN_EXPANSIONS.indexOf(pattern.charAt(0)) >= 0;
    }

    boolean mayBecomeSeveralWords() {
        return splitByTheShell || holdsAnOpenGlob();
    }

    private boolean holdsAnOpenGlob() {
        for (int at = 0; at < pattern.length(); at++) {
            if (pattern.charAt(at) == ESCAPE) {
                at++;
            } else if (pattern.startsWith(PARAMETER_OPENING, at)) {
                at = parameterEnd(at);
            } else if (OPEN_GLOBS.indexOf(pattern.charAt(at)) >= 0) {
                return true;
            }
        }
        return false;
    }

    private int parameterEnd(int opening) {
        int depth = 1;
        int at = opening + PARAMETER_OPENING.length();
        while (at < pattern.length() && depth > 0) {
            if (pattern.startsWith(PARAMETER_OPENING, at)) {
                depth++;
                at += PARAMETER_OPENING.length();
            } else {
                depth -= pattern.charAt(at++) == '}' ? 1 : 0;
            }
        }
        return at - 1;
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
        return new ShellWord(withoutEscapes(spread), spread, substitutions, redirection, ansiCQuoted, splitByTheShell, quotedBesideAName);
    }

    private static String withoutEscapes(String pattern) {
        StringBuilder text = new StringBuilder();
        for (int at = 0; at < pattern.length(); at++) {
            boolean escapes = pattern.charAt(at) == ESCAPE && at + 1 < pattern.length();
            char character = pattern.charAt(escapes ? ++at : at);
            if (escapes || character != DROPPED_DOLLAR) {
                text.append(character);
            }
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
