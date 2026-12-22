package io.github.ythibos.edi.claude;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.personality.Mood;

class PersonalitySkillTest {

    private static final Path CLAUDE_LAYER = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize().resolve("claude");
    private static final String ESCAPED_PIPE = "\\|";
    private static final String PIPE = "|";

    @Test
    void holdsEveryMoodWithItsSignsAndHowItIsAnswered() throws IOException {
        List<String> catalogue = catalogueRows();

        for (Mood mood : Mood.values()) {
            assertThat(catalogue).as(mood.word()).filteredOn(row -> row.endsWith("| " + mood.word() + " | " + mood.howToAnswer() + " |"))
                    .singleElement().satisfies(row -> assertThat(row).contains(mood.signs()));
        }
    }

    @Test
    void leavesTheMarksOfAJokeAndOfSarcasmToTheCaptainsWords() throws IOException {
        try (Stream<Path> skills = Files.list(CLAUDE_LAYER.resolve("skills"))) {
            assertThat(skills.map(skill -> skill.getFileName().toString())).doesNotContain("joke", "j", "jk", "s");
        }
    }

    private static List<String> catalogueRows() throws IOException {
        return Files.readAllLines(CLAUDE_LAYER.resolve("skills/edi-personality/SKILL.md")).stream()
                .map(line -> line.replace(ESCAPED_PIPE, PIPE))
                .toList();
    }
}
