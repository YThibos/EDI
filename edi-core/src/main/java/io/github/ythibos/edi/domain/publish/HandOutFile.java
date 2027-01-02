package io.github.ythibos.edi.domain.publish;

import java.util.List;

public record HandOutFile(String name, HandOutPart part, List<String> strings) {

    public HandOutFile {
        strings = List.copyOf(strings);
    }

    public static HandOutFile read(String name, byte[] content) {
        return new HandOutFile(name, HandOutPart.of(name), PrintableStrings.in(content));
    }

    public String placeOf(int string) {
        return "string " + (string + 1) + " of " + name;
    }

    public String placeOfRun(int first, int last) {
        return first == last ? placeOf(first) : "strings " + (first + 1) + " to " + (last + 1) + " of " + name;
    }
}
