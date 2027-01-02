package io.github.ythibos.edi.domain.guard;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ShellParser {

    private static final int DEEPEST_NESTING = 12;
    private static final String COMMAND_SEPARATORS = ";&|()";
    private static final String REDIRECTION_CHARACTERS = "<>&|";
    private static final String WORD_BREAKS = " \t\n;&|()<>";
    private static final String DOUBLE_QUOTE_ESCAPES = "\"\\$`\n";
    private static final String HEREDOC_ESCAPES = "\\$`\n";
    private static final String PARAMETER_ESCAPES = DOUBLE_QUOTE_ESCAPES + "}'";
    private static final Pattern SINGLE_QUOTED_ALIKE_IN_EVERY_SHELL = Pattern.compile("'(?:[^'\"{}$`\\\\]|\\\\[A-Za-z0-9])*+'");
    private static final String BRACE_SUBSTITUTION_OPENERS = " \t\n|";
    private static final Pattern ASSIGNMENT = Pattern.compile("[A-Za-z_]\\w*+\\+?=.*", Pattern.DOTALL);
    private static final Pattern PROGRAM_BY_DEFAULT = Pattern.compile(
            "\"?\\$\\{[A-Za-z_]\\w*+:?[-=](?<program>[^{}\"'$`\\\\;|&\\n()<>]*+)(?:}\"?(?<rest>[^;|&\\n()<>]*+)|(?!}))");
    private static final Pattern STARTS_OF_A_COMMAND = Pattern.compile("[;|&\\n(]");
    private static final String NOTHING_IN_QUOTES = "''";
    private static final String EXTENDED_GLOB_OPENERS = "?*+@!";
    private static final String QUOTES_AND_ESCAPES = "'\"\\`$\n";
    private static final String SUBSTITUTION_OPENERS = "$<>";
    private static final String ARRAY_SPACE = " \t\n";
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
    private final List<Expansion> expansionsWithCommands = new ArrayList<>();
    private final Deque<HereDocumentMark> heredocs = new ArrayDeque<>();
    private List<ShellWord> words = new ArrayList<>();
    private int position;
    private int openSubshells;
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
        ShellParser parser = new ShellParser(text, 0, nesting, false);
        parser.parse();
        return parser.commands;
    }

    static HereDocuments hereDocumentsIn(String text) {
        ShellParser parser = new ShellParser(text, 0, 0, false);
        parser.parse();
        return new HereDocuments(parser.hereDocuments, parser.bodiesStart < 0 ? text.length() : parser.bodiesStart);
    }

    static List<ShellCommand> substitutionsIn(String text, int nesting) {
        return new ShellParser(text, 0, nesting, false).substitutionsInTheText();
    }

    private void parse() {
        while (!atEnd() && !closed) {
            char character = current();
            if (character == ' ' || character == '\t') {
                position++;
            } else if (character == '\n') {
                endCommand();
                position++;
                readHeredocBodies();
            } else if (character == '#') {
                requireNoParenthesisBefore();
                skipComment();
            } else if (startsRedirection()) {
                readRedirection();
            } else if (COMMAND_SEPARATORS.indexOf(character) >= 0) {
                readSeparator(character);
            } else {
                readWord(NOT_REDIRECTED);
            }
        }
        endCommand();
    }

    private void requireNoParenthesisBefore() {
        char before = position > 0 ? text.charAt(position - 1) : ' ';
        boolean startsASubstitution = position > 1 && SUBSTITUTION_OPENERS.indexOf(text.charAt(position - 2)) >= 0;
        if (before == ')' || before == '(' && !startsASubstitution) {
            throw new UnreadableCommand("The command writes a # straight behind a parenthesis, which shells read as a comment or as text, so the guard cannot tell"
                    + " what it runs.");
        }
    }

    private void readSeparator(char separator) {
        if (separator == '(' && position > 0 && text.charAt(position - 1) == '=') {
            new ShellParser(text, position + 1, nesting + 1, true).requireAnArray();
        }
        Optional<Arithmetic> arithmetic = separator == '(' && peek(1) == '(' ? arithmeticFrom(position + 2) : Optional.empty();
        if (arithmetic.isPresent()) {
            addWhatRunsInside(arithmetic.get().commands());
            position = arithmetic.get().end();
            return;
        }
        endCommand();
        if (separator == ')' && substitution && openSubshells == 0) {
            closed = true;
        } else {
            openSubshells += subshellStepOf(separator);
            position++;
        }
    }

    private void requireAnArray() {
        while (!atEnd() && current() != ')') {
            if (ARRAY_SPACE.indexOf(current()) >= 0) {
                position++;
            } else if (current() == '#') {
                skipComment();
            } else if (startsAProcessSubstitution()) {
                position++;
                words.add(processSubstitution());
            } else if (WORD_BREAKS.indexOf(current()) >= 0) {
                throw noArray();
            } else {
                readWord(NOT_REDIRECTED);
            }
        }
        boolean gluedToAWord = position + 1 < text.length() && WORD_BREAKS.indexOf(peek(1)) < 0;
        if (atEnd() || gluedToAWord) {
            throw noArray();
        }
    }

    private static UnreadableCommand noArray() {
        return new UnreadableCommand("The command opens an array that holds more than words, which shells skip or read in their own way, so the guard cannot tell"
                + " what runs behind it.");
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
        if (startsAProcessSubstitution()) {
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

    private boolean startsAProcessSubstitution() {
        return (current() == '<' || current() == '>') && peek(1) == '(';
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
        boolean indentedByTabs = !atEnd() && current() == '-';
        position += indentedByTabs ? 1 : 0;
        skipBlanks();
        HereDocumentDelimiter delimiter = HereDocumentDelimiter.writtenAt(text, position);
        position = delimiter.end();
        heredocs.add(new HereDocumentMark(delimiter.text(), !delimiter.quoted(), indentedByTabs, substitution));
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
            HereDocumentMark mark = heredocs.remove();
            HereDocumentMark.Body body = mark.bodyIn(text, position);
            if (mark.expanded()) {
                addWhatRunsInside(substitutionsIn(body.text(), nesting));
            }
            position = body.end();
        }
    }

    private List<ShellCommand> substitutionsInTheText() {
        WrittenWord written = new WrittenWord();
        List<ShellCommand> substitutions = new ArrayList<>();
        while (!atEnd()) {
            readExpandedPart(written, substitutions, HEREDOC_ESCAPES);
        }
        return substitutions;
    }

    private void addWhatRunsInside(List<ShellCommand> substitutions) {
        if (!substitutions.isEmpty()) {
            commands.add(List.of(new WrittenWord().word(substitutions, Redirection.NONE)));
        }
    }

    private void skipComment() {
        position = lineEndFrom(position);
    }

    private void readWord(Function<String, Redirection> redirection) {
        WrittenWord written = new WrittenWord();
        List<ShellCommand> substitutions = new ArrayList<>(startsTheCommand() ? runByADefault() : List.of());
        while (!atEnd() && (WORD_BREAKS.indexOf(current()) < 0 || startsAGlobGroup(written))) {
            readWordPart(written, substitutions);
        }
        if (written.holdsABraceOfAGroup()) {
            throw new UnreadableCommand("The command glues a brace to a word, which zsh reads as the start or the end of a group of commands, so the guard cannot"
                    + " tell what it runs.");
        }
        words.add(written.word(substitutions, namesAFileDescriptor(written.text()) ? Redirection.DESCRIPTOR : redirection.apply(written.text())));
    }

    private boolean startsTheCommand() {
        return words.stream().allMatch(word -> ASSIGNMENT.matcher(word.text()).matches());
    }

    private List<ShellCommand> runByADefault() {
        Matcher named = PROGRAM_BY_DEFAULT.matcher(text).region(position, text.length());
        if (!named.lookingAt()) {
            return List.of();
        }
        return ShellScript.commandsIn(named.group("program") + Optional.ofNullable(named.group("rest")).orElse(""), nesting + 1);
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
        char character = current();
        written.splitWhen(startsAnUnquotedExpansion(character));
        if (character == '\\') {
            readEscaped(written);
        } else if (character == '\'') {
            readSingleQuoted(written);
        } else if (character == '"') {
            readDoubleQuoted(written, substitutions);
        } else if (character == '$' && peek(1) == '$') {
            readProcessId(written, "{('");
        } else if (character == '$' && peek(1) == '\'') {
            position++;
            readAnsiQuoted(written);
        } else if (character == '$' && peek(1) == '{') {
            readUnquotedParameter(written, substitutions);
        } else if (character == '$' && peek(1) == '(' && peek(2) == '(') {
            readArithmetic(written, substitutions);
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
        } else if (character == '$' && peek(1) == '$') {
            readProcessId(written, "{(");
        } else if (character == '$' && peek(1) == '{') {
            readParameter(written, substitutions);
        } else if (character == '$' && peek(1) == '(' && peek(2) == '(') {
            readArithmetic(written, substitutions);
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

    private void readProcessId(WrittenWord written, String readInSeveralWaysAfterIt) {
        if (readInSeveralWaysAfterIt.indexOf(peek(2)) >= 0) {
            throw new UnreadableCommand("The command writes $$ straight before a brace, a parenthesis or a quote, which shells read differently, so the guard"
                    + " cannot tell what it runs.");
        }
        openAsWritten(written, "$$".length());
    }

    private void openAsWritten(WrittenWord written, int length) {
        int end = Math.min(position + length, text.length());
        text.substring(position, end).chars().forEach(character -> written.open((char) character));
        position = end;
    }

    private void readParameter(WrittenWord written, List<ShellCommand> substitutions) {
        openAnExpansion(written);
        while (!atEnd() && current() != '}') {
            if (current() == '"') {
                readDoubleQuoted(written, substitutions);
            } else if (current() == '\'') {
                readSingleQuotedInAParameter(written);
            } else {
                readExpandedPart(written, substitutions, PARAMETER_ESCAPES);
            }
        }
        closeAnExpansion(written);
    }

    private void openAnExpansion(WrittenWord written) {
        if (BRACE_SUBSTITUTION_OPENERS.indexOf(peek(2)) >= 0) {
            throw new UnreadableCommand("The command opens a ${ with a blank or a pipe behind it, which newer shells run as a command, so the guard cannot tell"
                    + " what it runs.");
        }
        openAsWritten(written, "${".length());
    }

    private void readSingleQuotedInAParameter(WrittenWord written) {
        Matcher quoted = SINGLE_QUOTED_ALIKE_IN_EVERY_SHELL.matcher(text).region(position, text.length());
        if (!quoted.lookingAt()) {
            throw new UnreadableCommand("The command holds a single quote inside a quoted ${...}, which shells read differently, so the guard cannot tell where"
                    + " the expansion ends.");
        }
        openAsWritten(written, quoted.end() - position);
    }

    private void closeAnExpansion(WrittenWord written) {
        if (atEnd()) {
            throw new UnreadableCommand("The command opens a ${ it never closes, so the guard cannot tell where the expansion ends.");
        }
        openAsWritten(written, "}".length());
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

    private void readUnquotedParameter(WrittenWord written, List<ShellCommand> substitutions) {
        int open = position;
        int openParentheses = 0;
        openAnExpansion(written);
        while (!atEnd() && current() != '}') {
            openParentheses = Math.max(0, openParentheses + subshellStepOf(current()));
            readUnquotedParameterPart(written, substitutions);
        }
        if (openParentheses > 0) {
            throw endsInSeveralPlaces();
        }
        if (STARTS_OF_A_COMMAND.matcher(text).region(open, position).find()) {
            expansionsWithCommands.add(new Expansion(open + "${".length(), position));
        }
        closeAnExpansion(written);
    }

    private void readUnquotedParameterPart(WrittenWord written, List<ShellCommand> substitutions) {
        boolean opensAnExtendedGlob = EXTENDED_GLOB_OPENERS.indexOf(current()) >= 0 && peek(1) == '(';
        if (current() == '{') {
            throw endsInSeveralPlaces();
        } else if (startsAProcessSubstitution()) {
            position++;
            readParenthesisedSubstitution(written, substitutions);
        } else if (opensAnExtendedGlob || WORD_BREAKS.indexOf(current()) >= 0) {
            openAsWritten(written, 1);
        } else {
            readWordPart(written, substitutions);
        }
    }

    private static UnreadableCommand endsInSeveralPlaces() {
        return new UnreadableCommand("The command holds a brace or an unclosed parenthesis inside an unquoted ${...}, which shells read differently, so the guard"
                + " cannot tell where the expansion ends.");
    }

    private void readArithmetic(WrittenWord written, List<ShellCommand> substitutions) {
        Optional<Arithmetic> arithmetic = arithmeticFrom(position + "$((".length());
        if (arithmetic.isEmpty()) {
            position++;
            readParenthesisedSubstitution(written, substitutions);
            return;
        }
        written.quoted(text.substring(position, arithmetic.get().end()));
        substitutions.addAll(arithmetic.get().commands());
        position = arithmetic.get().end();
    }

    private Optional<Arithmetic> arithmeticFrom(int start) {
        ShellParser inner = new ShellParser(text, start, nesting + 1, true);
        return inner.readArithmeticExpression().map(commands -> new Arithmetic(commands, inner.position));
    }

    private Optional<List<ShellCommand>> readArithmeticExpression() {
        WrittenWord expression = new WrittenWord();
        List<ShellCommand> run = new ArrayList<>();
        boolean holdsAnAmbiguousQuote = false;
        while (!atEnd() && (current() != ')' || openSubshells > 0)) {
            openSubshells += subshellStepOf(current());
            holdsAnAmbiguousQuote |= readArithmeticPart(expression, run);
        }
        if (peek(0) != ')' || peek(1) != ')') {
            return Optional.empty();
        }
        if (holdsAnAmbiguousQuote) {
            throw quotedInArithmetic();
        }
        position += "))".length();
        run.addAll(assignmentsIn(expression.text()));
        return Optional.of(run);
    }

    private boolean readArithmeticPart(WrittenWord expression, List<ShellCommand> run) {
        if (current() == '\'') {
            int open = position;
            readSingleQuoted(expression);
            requireNoArithmeticEndIn(text.substring(open, position));
            return true;
        }
        if (current() == '"') {
            return readDoubleQuotedInArithmetic(expression, run);
        }
        readExpandedPart(expression, run, DOUBLE_QUOTE_ESCAPES);
        return false;
    }

    private static void requireNoArithmeticEndIn(String quoted) {
        if (quoted.contains("))")) {
            throw quotedInArithmetic();
        }
    }

    private static UnreadableCommand quotedInArithmetic() {
        return new UnreadableCommand("The command holds a single quote, or a parenthesis in double quotes, in an arithmetic expression, which shells read"
                + " differently, so the guard cannot tell where the expression ends.");
    }

    private boolean readDoubleQuotedInArithmetic(WrittenWord expression, List<ShellCommand> run) {
        boolean holdsAParenthesis = false;
        position++;
        while (!atEnd() && current() != '"') {
            holdsAParenthesis |= subshellStepOf(current()) != 0;
            requireNoArithmeticEndIn(text.substring(position, Math.min(position + 2, text.length())));
            readExpandedPart(expression, run, DOUBLE_QUOTE_ESCAPES);
        }
        position = Math.min(position + 1, text.length());
        return holdsAParenthesis;
    }

    private static List<ShellCommand> assignmentsIn(String expression) {
        List<String> assigned = ArithmeticAssignments.namesIn(expression);
        return assigned.isEmpty() ? List.of() : List.of(ShellCommand.withoutAProgram(List.of(), assigned));
    }

    private void readParenthesisedSubstitution(WrittenWord written, List<ShellCommand> substitutions) {
        ShellParser inner = new ShellParser(text, position + 1, nesting + 1, true);
        inner.parse();
        if (!inner.closed) {
            throw new UnreadableCommand("The command opens a substitution it never closes, so the guard cannot tell where it ends.");
        }
        written.quoted("$(" + text.substring(position + 1, inner.position) + ")");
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

    private void endCommand() {
        if (!words.isEmpty()) {
            commands.add(words);
            words = new ArrayList<>();
        }
        expansionsWithCommands.forEach(expansion -> addWhatRunsInside(commandsStartedIn(expansion)));
        expansionsWithCommands.clear();
    }

    private List<ShellCommand> commandsStartedIn(Expansion expansion) {
        String inside = text.substring(expansion.start(), expansion.end());
        String behind = text.substring(expansion.end() + "}".length(), Math.min(position, text.length()));
        boolean betweenWords = WORD_BREAKS.replace(")", "").indexOf(inside.charAt(inside.length() - 1)) >= 0;
        return ShellScript.commandsAfterTheFirstIn(inside + (betweenWords ? "" : NOTHING_IN_QUOTES) + behind, nesting + 1);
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

    private record Expansion(int start, int end) {
    }

    private record Arithmetic(List<ShellCommand> commands, int end) {
    }

    private static final class WrittenWord {

        private static final String EXPANSION_CHARACTERS = "\\*?[]{},~$@!+()|";

        private final StringBuilder text = new StringBuilder();
        private final StringBuilder pattern = new StringBuilder();
        private boolean ansiCQuoted;
        private boolean splitByTheShell;
        private int openBraces;
        private boolean endsWithAnUnopenedBrace;

        void open(char character) {
            endsWithAnUnopenedBrace = character == '}' && openBraces == 0;
            openBraces += character == '{' ? 1 : 0;
            openBraces -= character == '}' && !endsWithAnUnopenedBrace ? 1 : 0;
            text.append(character);
            pattern.append(character);
        }

        void quoted(String characters) {
            characters.chars().forEach(character -> quoted((char) character));
        }

        void quoted(char character) {
            endsWithAnUnopenedBrace = false;
            text.append(character);
            if (EXPANSION_CHARACTERS.indexOf(character) >= 0) {
                pattern.append('\\');
            }
            pattern.append(character);
        }

        boolean holdsABraceOfAGroup() {
            boolean opensOne = openBraces > 0 && pattern.charAt(0) == '{';
            return text.length() > 1 && (endsWithAnUnopenedBrace || opensOne);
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
            return new ShellWord(text(), pattern.toString(), substitutions, redirection, ansiCQuoted, splitByTheShell);
        }
    }
}
