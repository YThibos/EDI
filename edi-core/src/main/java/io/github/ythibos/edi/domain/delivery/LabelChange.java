package io.github.ythibos.edi.domain.delivery;

import java.util.List;

public record LabelChange(List<String> added, List<String> removed) {

    public static final LabelChange NONE = new LabelChange(List.of(), List.of());

    public LabelChange {
        added = List.copyOf(added);
        removed = List.copyOf(removed);
    }

    public static LabelChange replacing(List<String> carried, String label) {
        return new LabelChange(carried.contains(label) ? List.of() : List.of(label), carried.stream().filter(other -> !other.equals(label)).toList());
    }
}
