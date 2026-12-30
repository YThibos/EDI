package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CommandsFromInput {

    private static final String XARGS = "xargs";
    private static final String USUAL_MARK = "{}";
    private static final Pattern REPLACEMENT = Pattern.compile("-[0rtpxo]*[Ii](?<short>.*)|--r[eplac]*(?:=(?<long>.*))?");

    private CommandsFromInput() {
    }

    static boolean hideWhatRuns(ShellCommand command) {
        return command.argumentsFromInput() && CommandWrappers.runsAnotherCommand(command.program())
                || command.runs(XARGS) && replacesAnUnusualMark(CommandWrappers.xargsOptionsOf(command));
    }

    private static boolean replacesAnUnusualMark(List<String> options) {
        for (int index = 0; index < options.size(); index++) {
            Matcher replacement = REPLACEMENT.matcher(options.get(index));
            if (replacement.matches() && !USUAL_MARK.equals(markOf(replacement, options, index))) {
                return true;
            }
        }
        return false;
    }

    private static String markOf(Matcher replacement, List<String> options, int index) {
        String joined = replacement.group("short") == null ? replacement.group("long") : replacement.group("short");
        if (joined != null && !joined.isEmpty()) {
            return joined;
        }
        boolean takesTheNextWord = options.get(index).endsWith("I") && index + 1 < options.size();
        return takesTheNextWord ? options.get(index + 1) : USUAL_MARK;
    }
}
