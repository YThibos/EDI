package io.github.ythibos.edi.domain.personality;

import java.util.List;

public record ScaleDescription(String slot, List<LevelDescription> levels) {

    public ScaleDescription {
        levels = List.copyOf(levels);
    }

    public LevelDescription at(Level level) {
        return levels.stream().filter(description -> description.level().equals(level)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No description is written for level " + level.value() + "."));
    }
}
