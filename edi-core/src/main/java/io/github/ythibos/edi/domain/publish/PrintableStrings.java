package io.github.ythibos.edi.domain.publish;

import java.util.ArrayList;
import java.util.List;

final class PrintableStrings {

    private static final int SHORTEST = 4;
    private static final int TWO_BYTES = 2;

    private PrintableStrings() {
    }

    static List<String> in(byte[] content) {
        List<String> strings = new ArrayList<>();
        collectSingleByteRuns(content, strings);
        collectTwoByteRuns(content, 0, strings);
        collectTwoByteRuns(content, 1, strings);
        return strings;
    }

    private static void collectSingleByteRuns(byte[] content, List<String> strings) {
        StringBuilder run = new StringBuilder();
        for (byte value : content) {
            if (isPrintable(value)) {
                run.append((char) value);
            } else {
                end(run, strings);
            }
        }
        end(run, strings);
    }

    private static void collectTwoByteRuns(byte[] content, int offset, List<String> strings) {
        StringBuilder run = new StringBuilder();
        for (int at = offset; at + 1 < content.length; at += TWO_BYTES) {
            if (isPrintable(content[at]) && content[at + 1] == 0) {
                run.append((char) content[at]);
            } else {
                end(run, strings);
            }
        }
        end(run, strings);
    }

    private static boolean isPrintable(byte value) {
        return value == '\t' || value >= ' ' && value <= '~';
    }

    private static void end(StringBuilder run, List<String> strings) {
        if (run.length() >= SHORTEST) {
            strings.add(run.toString());
        }
        run.setLength(0);
    }
}
