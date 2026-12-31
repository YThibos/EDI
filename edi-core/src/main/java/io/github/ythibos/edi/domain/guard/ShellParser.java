package io.github.ythibos.edi.domain.guard;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

final class ShellParser {

    private static final int DEEPEST_NESTING = 12;
    private static final String COMMAND_SEPARATORS = ";&|()";
    private static final String REDIRECTION_CHARACTERS = "<>&|";
    private static final String WORD_BREAKS = " \t\n;&|()<>";
    private static final String DOUBLE_QUOTE_ESCAPES = "\"\\$`\n";
    private static final String HEREDOC_ESCAPES = "\\$`\n";
    private static final String EXTENDED_GLOB_OPENERS = "?*+@!";
    private static final char LOCALE_STRING_MARK = '#';
    private static final char UNREADABLE_EXPANSION_MARK = '*';
    private static final String PARAMETER_OPENING = "${";
    private static final String ARITHMETIC_OPENING = "$((";
    private static final Pattern CASE_OR_HEREDOC = Pattern.compile("\\bcase\\b|<<");
    private static final Pattern UNPAIRABLE = Pattern.compile("[\"'\\\\`$()<>]");
    private static final String QUOTES = "'\"";
    private static final String QUOTING_CHARACTERS = QUOTES + "\\";
    private static final String QUOTES_AND_ESCAPES = "'\"\\`$\n";
    private static final String EMPTY_GROUP = "()";
    private static final Pattern SEVERAL_WORDS_IN_DOUBLE_QUOTES = Pattern.compile("\\$(?:[~^]*(?:[@=]|[A-Za-z_][A-Za-z0-9_]*\\[@)"
            + "|\\{(?:[~^]*[@(=!]|[^}]*(?:\\[@\\]|\\$[~^]*[@=]|\\$\\{[~^]*[@(=!])))");
    private static final String EXPLICIT_QUALIFIERS = "#q";
    private static final Pattern CODE_RUNNING_QUALIFIER = Pattern.compile("\\+[A-Za-z_]");
    private static final Pattern FILE_DESCRIPTOR = Pattern.compile("[0-9]+|\\{[A-Za-z_][A-Za-z0-9_]*\\}");
    private static final Function<String, Redirection> NOT_REDIRECTED = _ -> Redirection.NONE;

    private final String text;
    private final int nesting;
    private final boolean substitution;
    private final List<List<ShellWord>> commands = new ArrayList<>();
    private final Deque<Heredoc> heredocs = new ArrayDeque<>();
    private List<ShellWord> words = new ArrayList<>();
    private int position;
    private int openSubshells;
    private boolean inTheLeadingAssignments = true;
    private boolean expandsInAHereDocument;
    private final List<ShellWord> leadingAssignments = new ArrayList<>();
    private boolean closed;
    private final List<HereDocuments.HereDocument> hereDocuments = new ArrayList<>();
    private int bodiesStart = -1;

    private ShellParser(String text, int start, int nesting, boolean substitution) {
        if (nesting > DEEPEST_NESTING) {
            throw new UnreadableCommand("The command nests more than " + DEEPEST_NESTING + " levels of commands inside commands.");
        }
        this.text = text;
        this.position = start;
        this.nesting = nesting;
        this.substitution = substitution;
    }

    static List<List<ShellWord>> simpleCommandsIn(String text, int nesting) {
        return parsedIn(text, nesting).commands();
    }

    static Parsed parsedIn(String text, int nesting) {
        ShellParser parser = new ShellParser(text, 0, nesting, false);
        parser.parse();
        return new Parsed(parser.commands, parser.leadingAssignments, parser.expandsInAHereDocument);
    }

    static HereDocuments hereDocumentsIn(String text) {
        ShellParser parser = new ShellParser(text, 0, 0, false);
        parser.parse();
        return new HereDocuments(parser.hereDocuments, parser.bodiesStart < 0 ? text.length() : parser.bodiesStart);
    }

    private void parse() {
        while (!atEnd() && !closed) {
            char character = current();
            if (character == ' ' || character == '\t') {
                position++;
            } else if (character == '\n') {
                endCommand(true);
                position++;
                readHeredocBodies();
            } else if (character == '#') {
                skipComment();
            } else if (startsRedirection()) {
                readRedirection();
            } else if (COMMAND_SEPARATORS.indexOf(character) >= 0) {
                readSeparator(character);
            } else {
                readWord(NOT_REDIRECTED);
            }
        }
        endCommand(true);
    }

    private void readSeparator(char separator) {
        endCommand(continuesTheSequence(separator));
        if (separator == ')' && substitution && openSubshells == 0) {
            closed = true;
        } else {
            openSubshells += subshellStepOf(separator);
            position++;
        }
    }

    private static int subshellStepOf(char separator) {
        return switch (separator) {
            case '(' -> 1;
            case ')' -> -1;
            default -> 0;
        };
    }

    private boolean startsRedirection() {
        char character = current();
        return character == '<' || character == '>' || character == '&' && peek(1) == '>';
    }

    private void readRedirection() {
        if ((current() == '<' || current() == '>') && peek(1) == '(') {
            position++;
            words.add(processSubstitution());
        } else if (text.startsWith("<<<", position)) {
            position += 3;
            readRedirectionTarget(_ -> Redirection.HERE_STRING);
        } else if (text.startsWith("<<", position)) {
            position += 2;
            readHeredocDelimiter();
        } else {
            String operator = redirectionOperator();
            readRedirectionTarget(target -> Redirection.through(operator, target));
        }
    }

    private ShellWord processSubstitution() {
        WrittenWord written = new WrittenWord();
        List<ShellCommand> substitutions = new ArrayList<>();
        readParenthesisedSubstitution(written, substitutions);
        return written.word(substitutions, Redirection.NONE);
    }

    private void readRedirectionTarget(Function<String, Redirection> redirection) {
        skipBlanks();
        if (!atEnd() && WORD_BREAKS.indexOf(current()) < 0) {
            readWord(redirection);
        }
    }

    private void readHeredocDelimiter() {
        int written = position;
        if (!atEnd() && current() == '-') {
            position++;
        }
        skipBlanks();
        StringBuilder delimiter = new StringBuilder();
        boolean quoted = false;
        while (!atEnd() && WORD_BREAKS.indexOf(current()) < 0) {
            char character = current();
            if (character == '\'' || character == '"' || character == '\\') {
                quoted = true;
            } else {
                delimiter.append(character);
            }
            position++;
        }
        heredocs.add(new Heredoc(delimiter.toString(), !quoted));
        hereDocuments.add(new HereDocuments.HereDocument(text.substring(written, position), programOfTheCurrentCommand()));
    }

    private String programOfTheCurrentCommand() {
        return words.isEmpty() ? "" : words.getFirst().text();
    }

    private String redirectionOperator() {
        int start = position;
        position++;
        while (!atEnd() && REDIRECTION_CHARACTERS.indexOf(current()) >= 0) {
            position++;
        }
        return text.substring(start, position);
    }

    private void readHeredocBodies() {
        if (!heredocs.isEmpty() && bodiesStart < 0) {
            bodiesStart = position;
        }
        while (!heredocs.isEmpty() && !atEnd()) {
            Heredoc heredoc = heredocs.peek();
            int lineEnd = lineEndFrom(position);
            if (text.substring(position, lineEnd).strip().equals(heredoc.delimiter())) {
                heredocs.remove();
                position = Math.min(lineEnd + 1, text.length());
            } else if (heredoc.expanded()) {
                readExpandedBodyLine();
            } else {
                position = Math.min(lineEnd + 1, text.length());
            }
        }
    }

    private void readExpandedBodyLine() {
        WrittenWord written = new WrittenWord();
        List<ShellCommand> substitutions = new ArrayList<>();
        while (!atEnd() && current() != '\n') {
            readExpandedPart(written, substitutions, HEREDOC_ESCAPES);
        }
        position = Math.min(position + 1, text.length());
        expandsInAHereDocument |= written.text().indexOf('$') >= 0 || written.text().indexOf('`') >= 0;
        if (!substitutions.isEmpty()) {
            commands.add(List.of(new WrittenWord().word(substitutions, Redirection.NONE)));
        }
    }

    private void skipComment() {
        position = lineEndFrom(position);
    }

    private void readWord(Function<String, Redirection> redirection) {
        WrittenWord written = new WrittenWord();
        List<ShellCommand> substitutions = new ArrayList<>();
        while (!atEnd() && (WORD_BREAKS.indexOf(current()) < 0 || startsAGlobGroup(written))) {
            readWordPart(written, substitutions);
        }
        words.add(written.word(substitutions, namesAFileDescriptor(written.text()) ? Redirection.DESCRIPTOR : redirection.apply(written.text())));
    }

    private boolean startsAGlobGroup(WrittenWord written) {
        if (current() != '(' || !continuesAWord(written.text())) {
            return false;
        }
        int end = groupEnd(position);
        if (end < 0) {
            throw new UnreadableCommand("The command attaches a group to a word that holds a quote, an escape or an expansion, so the guard cannot tell which files it globs.");
        }
        return end > position + EMPTY_GROUP.length();
    }

    private static boolean continuesAWord(String before) {
        return !before.isEmpty() && !before.endsWith("=");
    }

    private boolean namesAFileDescriptor(String written) {
        boolean redirectedNext = !atEnd() && (current() == '<' || current() == '>');
        return redirectedNext && FILE_DESCRIPTOR.matcher(written).matches();
    }

    private void readWordPart(WrittenWord written, List<ShellCommand> substitutions) {
        int start = position;
        char character = current();
        written.splitWhen(startsAnUnquotedExpansion(character));
        if (character == '\\') {
            readEscaped(written);
        } else if (character == '\'') {
            readSingleQuoted(written);
        } else if (character == '"') {
            readDoubleQuoted(written, substitutions);
        } else if (character == '$' && peek(1) == '\'') {
            position++;
            readAnsiQuoted(written);
        } else if (character == '$' && peek(1) == '"') {
            written.open(character);
            written.open(LOCALE_STRING_MARK);
            position++;
        } else if (character == '$' && peek(1) == '(' && peek(2) == '(') {
            readArithmetic(written);
        } else if (character == '$' && peek(1) == '(') {
            position++;
            readParenthesisedSubstitution(written, substitutions);
        } else if (character == '`') {
            readBacktickSubstitution(written, substitutions);
        } else if (EXTENDED_GLOB_OPENERS.indexOf(character) >= 0 && peek(1) == '(' && groupEnd(position + 1) > 0) {
            readGlobGroup(written, substitutions, position + 1);
        } else if (character == '(') {
            readGlobGroup(written, substitutions, position);
        } else {
            written.open(character);
            position++;
        }
        written.quoteBesideAName(quotesATokenBesideAName(start));
    }

    private boolean startsAnUnquotedExpansion(char character) {
        boolean anArithmeticOrAQuote = peek(1) == '\'' || peek(1) == '"' || peek(1) == '(' && peek(2) == '(';
        return character == '`' || character == '$' && !anArithmeticOrAQuote;
    }

    private int groupEnd(int open) {
        int depth = 0;
        for (int at = open; at < text.length(); at++) {
            char character = text.charAt(at);
            if (character == '(') {
                depth++;
            } else if (character == ')' && --depth == 0) {
                return at + 1;
            } else if (QUOTES_AND_ESCAPES.indexOf(character) >= 0) {
                return -1;
            }
        }
        return -1;
    }

    private void readGlobGroup(WrittenWord written, List<ShellCommand> substitutions, int open) {
        int end = groupEnd(open);
        if (runsCodeAsAQualifier(text.substring(open + 1, end - 1), endsTheWord(end))) {
            throw new UnreadableCommand("The command ends a glob with a zsh qualifier list that can run code (e or +), so the guard cannot tell what it runs.");
        }
        text.substring(position, end).chars().forEach(character -> written.open((char) character));
        substitutions.addAll(ShellScript.commandsIn(text.substring(open + 1, end - 1), nesting + 1));
        position = end;
    }

    private boolean endsTheWord(int end) {
        return end >= text.length() || WORD_BREAKS.indexOf(text.charAt(end)) >= 0 && text.charAt(end) != '(';
    }

    private static boolean runsCodeAsAQualifier(String inside, boolean trailing) {
        boolean qualifiers = inside.startsWith(EXPLICIT_QUALIFIERS) || trailing && inside.indexOf('|') < 0 && inside.indexOf('(') < 0;
        return qualifiers && (inside.indexOf('e') >= 0 || CODE_RUNNING_QUALIFIER.matcher(inside).find());
    }

    private void readEscaped(WrittenWord written) {
        position++;
        if (!atEnd()) {
            if (current() != '\n') {
                written.quoted(current());
            }
            position++;
        }
    }

    private void readSingleQuoted(WrittenWord written) {
        int closing = text.indexOf('\'', position + 1);
        int end = closing < 0 ? text.length() : closing;
        written.quoted(text.substring(position + 1, end));
        position = Math.min(end + 1, text.length());
    }

    private void readAnsiQuoted(WrittenWord written) {
        position++;
        int start = position;
        while (!atEnd() && current() != '\'') {
            if (current() == '\\' && position + 1 < text.length()) {
                AnsiCEscape escape = AnsiCEscape.after(text, position + 1);
                requireNothingBeside(escape, start);
                written.quotedAnsiC(escape.endsTheString() ? "" : escape.characters());
                position = escape.end();
            } else {
                written.quotedAnsiC(String.valueOf(current()));
                position++;
            }
        }
        position = Math.min(position + 1, text.length());
    }

    private void requireNothingBeside(AnsiCEscape escape, int start) {
        boolean standsAlone = position == start && (escape.end() >= text.length() || text.charAt(escape.end()) == '\'');
        if (escape.endsTheString() && !standsAlone) {
            throw new UnreadableCommand("The command spells the end of a string inside a $'...' word, so the guard cannot tell which part of it runs.");
        }
    }

    private void readDoubleQuoted(WrittenWord written, List<ShellCommand> substitutions) {
        position++;
        while (!atEnd() && current() != '"') {
            readExpandedPart(written, substitutions, DOUBLE_QUOTE_ESCAPES);
        }
        position = Math.min(position + 1, text.length());
    }

    private void readExpandedPart(WrittenWord written, List<ShellCommand> substitutions, String escapable) {
        char character = current();
        written.splitWhen(startsAListInDoubleQuotes());
        if (character == '\\' && position + 1 < text.length() && escapable.indexOf(peek(1)) >= 0) {
            position++;
            if (current() != '\n') {
                written.quoted(current());
            }
            position++;
        } else if (character == '$' && peek(1) == '{') {
            readParameter(written);
        } else if (character == '$' && peek(1) == '(' && peek(2) == '(') {
            readArithmetic(written);
        } else if (character == '$' && peek(1) == '(') {
            position++;
            readParenthesisedSubstitution(written, substitutions);
        } else if (character == '`') {
            readBacktickSubstitution(written, substitutions);
        } else if (character == '$') {
            written.open(character);
            position++;
        } else {
            written.quoted(character);
            position++;
        }
    }

    private boolean startsAListInDoubleQuotes() {
        return SEVERAL_WORDS_IN_DOUBLE_QUOTES.matcher(text).region(position, text.length()).lookingAt();
    }

    private void readParameter(WrittenWord written) {
        int closing = text.indexOf('}', position);
        int stop = closing < 0 ? text.length() : closing + 1;
        String parameter = text.substring(position, stop);
        parameter.chars().forEach(character -> written.open((char) character));
        markWhenTheParserCannotPair(written, parameter.substring(PARAMETER_OPENING.length()));
        position = stop;
    }

    private void readArithmetic(WrittenWord written) {
        int end = text.indexOf("))", position + 3);
        int stop = end < 0 ? text.length() : end + 2;
        String arithmetic = text.substring(position, stop);
        written.quoted(arithmetic);
        markWhenTheParserCannotPair(written, arithmetic.substring(ARITHMETIC_OPENING.length()).replaceFirst("\\)\\)$", ""));
        position = stop;
    }

    private static void markWhenTheParserCannotPair(WrittenWord written, String body) {
        if (UNPAIRABLE.matcher(body).find()) {
            written.open(UNREADABLE_EXPANSION_MARK);
        }
    }

    private void readParenthesisedSubstitution(WrittenWord written, List<ShellCommand> substitutions) {
        ShellParser inner = new ShellParser(text, position + 1, nesting + 1, true);
        inner.parse();
        written.quoted("$(" + text.substring(position + 1, inner.position) + ")");
        if (CASE_OR_HEREDOC.matcher(text.substring(position + 1, inner.position)).find()) {
            written.open(UNREADABLE_EXPANSION_MARK);
        }
        substitutions.addAll(ShellScript.commandsOf(inner.commands, nesting + 1));
        position = Math.min(inner.position + 1, text.length());
    }

    private void readBacktickSubstitution(WrittenWord written, List<ShellCommand> substitutions) {
        StringBuilder inner = new StringBuilder();
        position++;
        while (!atEnd() && current() != '`') {
            if (current() == '\\' && peek(1) == '`') {
                position++;
            }
            inner.append(current());
            position++;
        }
        position = Math.min(position + 1, text.length());
        written.quoted("`" + inner + "`");
        substitutions.addAll(ShellScript.commandsIn(inner.toString(), nesting + 1));
    }

    private boolean quotesATokenBesideAName(int start) {
        if (text.charAt(start) == '$') {
            return start + 1 < text.length() && QUOTES.indexOf(text.charAt(start + 1)) >= 0;
        }
        boolean quotes = QUOTING_CHARACTERS.indexOf(text.charAt(start)) >= 0;
        return quotes && (start > 0 && joinsAName(text.charAt(start - 1)) || position < text.length() && joinsAName(text.charAt(position)));
    }

    private static boolean joinsAName(char character) {
        return Character.isLetterOrDigit(character) || character == '_' || QUOTING_CHARACTERS.indexOf(character) >= 0;
    }

    private boolean continuesTheSequence(char separator) {
        return separator == ';' || separator == '&' && (peek(1) == '&' || position > 0 && text.charAt(position - 1) == '&');
    }

    private void endCommand(boolean continuesTheSequence) {
        inTheLeadingAssignments &= continuesTheSequence;
        if (!words.isEmpty()) {
            inTheLeadingAssignments &= onlyAssigns(words);
            if (inTheLeadingAssignments) {
                leadingAssignments.addAll(words);
            }
            commands.add(words);
            words = new ArrayList<>();
        }
    }

    private static boolean onlyAssigns(List<ShellWord> words) {
        return words.stream().allMatch(word -> !word.redirectionTarget() && !word.isSubstituted() && CommandWrappers.assignedVariable(word.text()).isPresent());
    }

    private void skipBlanks() {
        while (!atEnd() && (current() == ' ' || current() == '\t')) {
            position++;
        }
    }

    private int lineEndFrom(int from) {
        int newline = text.indexOf('\n', from);
        return newline < 0 ? text.length() : newline;
    }

    private boolean atEnd() {
        return position >= text.length();
    }

    private char current() {
        return text.charAt(position);
    }

    private char peek(int ahead) {
        int at = position + ahead;
        return at < text.length() ? text.charAt(at) : '\0';
    }

    record Parsed(List<List<ShellWord>> commands, List<ShellWord> leadingAssignments, boolean expandsInAHereDocument) {
    }

    private record Heredoc(String delimiter, boolean expanded) {
    }

    private static final class WrittenWord {

        private static final String EXPANSION_CHARACTERS = "\\*?[]{},~$@!+()|";

        private final StringBuilder text = new StringBuilder();
        private final StringBuilder pattern = new StringBuilder();
        private boolean ansiCQuoted;
        private boolean splitByTheShell;
        private boolean quotedBesideAName;

        void open(char character) {
            text.append(character);
            pattern.append(character);
        }

        void quoted(String characters) {
            characters.chars().forEach(character -> quoted((char) character));
        }

        void quoted(char character) {
            text.append(character);
            if (EXPANSION_CHARACTERS.indexOf(character) >= 0) {
                pattern.append('\\');
            }
            pattern.append(character);
        }

        void quoteBesideAName(boolean beside) {
            quotedBesideAName |= beside;
        }

        void splitWhen(boolean split) {
            splitByTheShell |= split;
        }

        void quotedAnsiC(String characters) {
            ansiCQuoted = true;
            quoted(characters);
        }

        String text() {
            return text.toString();
        }

        ShellWord word(List<ShellCommand> substitutions, Redirection redirection) {
            return new ShellWord(text(), pattern.toString(), substitutions, redirection, ansiCQuoted, splitByTheShell, quotedBesideAName);
        }
    }
}
