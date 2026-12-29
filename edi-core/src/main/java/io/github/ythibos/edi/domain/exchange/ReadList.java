package io.github.ythibos.edi.domain.exchange;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record ReadList(Set<String> names) {

    public static final String FILE = "read.txt";

    public ReadList {
        names = Set.copyOf(names);
    }

    public static ReadList of(Stream<String> contents) {
        return new ReadList(contents.flatMap(String::lines).map(String::strip).filter(line -> !line.isEmpty()).collect(Collectors.toSet()));
    }

    public boolean confirms(MessageName name) {
        return names.contains(name.value());
    }

    public static String confirming(String content, MessageName name) {
        return content.isEmpty() || content.endsWith("\n") ? content + name + "\n" : content + "\n" + name + "\n";
    }
}
