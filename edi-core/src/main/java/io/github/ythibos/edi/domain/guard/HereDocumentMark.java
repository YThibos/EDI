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
            if (inASubstitution && ending.startsWith(delimiter + SUBSTITUTION_END)) {
                return new Body(script.substring(start, at), script.indexOf(delimiter, at) + delimiter.length());
            }
            at = line.next();
        }
        return new Body(script.substring(Math.min(start, script.length())), script.length());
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
