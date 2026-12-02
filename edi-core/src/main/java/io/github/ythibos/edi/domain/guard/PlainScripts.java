package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PlainScripts {

    private static final String LINE_CONTINUATION = "\\\n";
    private static final String ARITHMETIC_COMMAND = "((";
    private static final String EXPANSION_OPENERS = "$`";
    private static final char COMMENT = '#';
    private static final String BEFORE_A_COMMENT = " \t\n;&|()<>";
    private static final char ESCAPE = '\\';
    private static final char SINGLE_QUOTE = '\'';
    private static final char DOUBLE_QUOTE = '"';
    private static final String REPORTING_PROGRAM = "edi";
    private static final Pattern QUOTED_DELIMITER = Pattern.compile("[ \\t]*(['\"])([A-Za-z0-9_]+)\\1");
    private static final String LINE_END = "\n";

    private PlainScripts() {
    }

    static boolean keepToAPlainGrammar(String script) {
        HereDocuments hereDocuments = ShellParser.hereDocumentsIn(script);
        return !script.contains(LINE_CONTINUATION)
                && !leavesThePlainGrammar(script.substring(0, hereDocuments.bodiesStart()))
                && endsInAtMostOneReport(script.substring(hereDocuments.bodiesStart()), hereDocuments.documents());
    }

    private static boolean leavesThePlainGrammar(String commands) {
        char quote = 0;
        for (int at = 0; at < commands.length(); at++) {
            char character = commands.charAt(at);
            if (opensWhatTheQuotesCannotFollow(commands, at, quote)) {
                return true;
            }
            if (character == ESCAPE && quote != SINGLE_QUOTE) {
                at++;
            } else if (character == quote) {
                quote = 0;
            } else if (quote == 0 && (character == SINGLE_QUOTE || character == DOUBLE_QUOTE)) {
                quote = character;
            }
        }
        return false;
    }

    private static boolean opensWhatTheQuotesCannotFollow(String commands, int at, char quote) {
        boolean expands = quote != SINGLE_QUOTE && EXPANSION_OPENERS.indexOf(commands.charAt(at)) >= 0;
        return expands || quote == 0 && (commands.startsWith(ARITHMETIC_COMMAND, at) || startsAComment(commands, at));
    }

    private static boolean startsAComment(String commands, int at) {
        return commands.charAt(at) == COMMENT && (at == 0 || BEFORE_A_COMMENT.indexOf(commands.charAt(at - 1)) >= 0);
    }

    private static boolean endsInAtMostOneReport(String bodies, List<HereDocuments.HereDocument> documents) {
        if (documents.isEmpty()) {
            return true;
        }
        return documents.size() == 1 && documents.getFirst().program().equals(REPORTING_PROGRAM)
                && quotedDelimiterOf(documents.getFirst()).filter(delimiter -> endsTheScript(bodies, delimiter)).isPresent();
    }

    private static Optional<String> quotedDelimiterOf(HereDocuments.HereDocument document) {
        Matcher quoted = QUOTED_DELIMITER.matcher(document.delimiterAsWritten());
        return quoted.matches() ? Optional.of(quoted.group(2)) : Optional.empty();
    }

    private static boolean endsTheScript(String body, String delimiter) {
        String lastLineEnded = body.endsWith(LINE_END) ? body.substring(0, body.length() - LINE_END.length()) : body;
        List<String> lines = List.of(lastLineEnded.split(LINE_END, -1));
        return lines.getLast().equals(delimiter) && lines.subList(0, lines.size() - 1).stream().noneMatch(line -> line.strip().equals(delimiter));
    }
}
