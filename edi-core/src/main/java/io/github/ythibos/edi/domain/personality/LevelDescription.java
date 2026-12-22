package io.github.ythibos.edi.domain.personality;

public record LevelDescription(Level level, String words, String example, String change) {

    private static final String CHANGE_OPENS = "⟦";
    private static final String CHANGE_CLOSES = "⟧";

    static LevelDescription at(int level, String words, String example, String change) {
        return new LevelDescription(Level.of(level), words, example, change);
    }

    public String exampleAsSaid() {
        return example.replace(CHANGE_OPENS, "").replace(CHANGE_CLOSES, "");
    }
}
