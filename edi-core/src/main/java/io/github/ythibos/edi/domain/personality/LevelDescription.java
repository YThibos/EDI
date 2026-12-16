package io.github.ythibos.edi.domain.personality;

public record LevelDescription(Level level, String words, String example, String change) {

    static LevelDescription at(int level, String words, String example, String change) {
        return new LevelDescription(Level.of(level), words, example, change);
    }
}
