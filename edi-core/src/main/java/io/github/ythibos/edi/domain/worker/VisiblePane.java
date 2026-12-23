package io.github.ythibos.edi.domain.worker;

import java.util.List;
import java.util.regex.Pattern;

public record VisiblePane(List<String> lines) {

    private static final int LAST_LINES = 12;
    private static final Pattern COLOUR_CODE = Pattern.compile("\u001b\\[[0-9;]*m");

    public VisiblePane {
        lines = List.copyOf(lines);
    }

    public List<String> lastLines() {
        int end = endOfTheText();
        return lines.subList(Math.max(0, end - LAST_LINES), end);
    }

    private int endOfTheText() {
        int end = lines.size();
        while (end > 0 && showsNothing(lines.get(end - 1))) {
            end--;
        }
        return end;
    }

    private static boolean showsNothing(String line) {
        return COLOUR_CODE.matcher(line).replaceAll("").isBlank();
    }
}
