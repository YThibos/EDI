package io.github.ythibos.edi.domain.guard;

record HereDocumentMark(String delimiter, boolean expanded, boolean indentedByTabs, boolean inASubstitution) {

    private static final char TAB = '\t';
    private static final char LINE_END = '\n';
    private static final char ESCAPE = '\\';
    private static final String SUBSTITUTION_END = ")";

    Body bodyIn(String script, int start) {
        int at = start;
        while (at < script.length()) {
            Line line = lineAt(script, at);
            String ending = indentedByTabs ? withoutLeadingTabs(line.text()) : line.text();
            if (ending.equals(delimiter)) {
                return new Body(script.substring(start, at), line.next());
            }
            if (inASubstitution && ending.startsWith(delimiter) && ending.indexOf(SUBSTITUTION_END, delimiter.length()) >= 0) {
                return new Body(script.substring(start, at), endInsideTheLine(script, at));
            }
            at = line.next();
        }
        return new Body(script.substring(Math.min(start, script.length())), script.length());
    }

    private int endInsideTheLine(String script, int lineStart) {
        int delimiterStart = lineStart;
        while (indentedByTabs && script.charAt(delimiterStart) == TAB) {
            delimiterStart++;
        }
        int end = delimiterStart + delimiter.length();
        if (!script.startsWith(delimiter + SUBSTITUTION_END, delimiterStart) || aWholeLineIsTheDelimiter(script, end)) {
            throw new UnreadableCommand("The command holds a line that starts with the end mark of a here-document inside a substitution, which shells read"
                    + " differently, so the guard cannot tell where the here-document ends.");
        }
        return end;
    }

    private boolean aWholeLineIsTheDelimiter(String script, int from) {
        int at = lineAt(script, from).next();
        while (at < script.length()) {
            Line line = lineAt(script, at);
            if (delimiter.equals(indentedByTabs ? withoutLeadingTabs(line.text()) : line.text())) {
                return true;
            }
            at = line.next();
        }
        return false;
    }

    private Line lineAt(String script, int start) {
        StringBuilder line = new StringBuilder();
        int at = start;
        while (at < script.length() && script.charAt(at) != LINE_END) {
            boolean escapes = expanded && script.charAt(at) == ESCAPE && at + 1 < script.length();
            if (!escapes) {
                line.append(script.charAt(at));
            } else if (script.charAt(at + 1) != LINE_END) {
                line.append(script, at, at + 2);
            }
            at += escapes ? 2 : 1;
        }
        return new Line(line.toString(), Math.min(at + 1, script.length()));
    }

    private static String withoutLeadingTabs(String line) {
        int start = 0;
        while (start < line.length() && line.charAt(start) == TAB) {
            start++;
        }
        return line.substring(start);
    }

    record Body(String text, int end) {
    }

    private record Line(String text, int next) {
    }
}
