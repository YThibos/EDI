package io.github.ythibos.edi.domain.personality;

import java.util.List;

public record ScaleDescription(String slot, List<LevelDescription> levels) {

    public ScaleDescription {
        levels = List.copyOf(levels);
    }
}
