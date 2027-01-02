package io.github.ythibos.edi.claude;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.AsksOfTheCaptain;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WalkThroughLimit;
import io.github.ythibos.edi.domain.dispatch.ItemReading;
import io.github.ythibos.edi.testing.StepExamples;

@Tag("adapter")
class ShipSkillTest {

    private static final Path SKILL = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize()
            .resolve("claude/skills/edi-ship/SKILL.md");

    @Test
    void statesTheRuleOnTheStepsAfterTheMergeWithItsReasonsItsCapsAndItsExamples() throws IOException {
        assertThat(Files.readString(SKILL)).contains(StepExamples.asWritten()).contains(StepKind.LOOK.reasonsInWords(), StepKind.WORD.reasonsInWords(),
                "more than " + WalkThroughLimit.STANDARD.stops() + " looks for the ticket", "more than " + AsksOfTheCaptain.MOST_WORDS + " asks for the captain's word");
    }

    @Test
    void statesTheReadingBeforeTheBuildWithItsPointsItsCapAndTheCommandThatRecordsIt() throws IOException {
        assertThat(Files.readString(SKILL)).contains("1. What is left out", "2. Behaviour in the cases the criteria do not name", "3. What a person will see",
                "4. Defaults", "5. What must not change", "names no trigger, or no response a person can check", "A technical choice is none",
                "lettered options and a recommendation", "Write each answer into the item as a requirement", "`mechanical`, or of size XS, skips this reading",
                "edi task questions <task> --none", "edi task questions <task> --asked D212,D213");
        assertThat(ItemReading.MOST_QUESTIONS).isEqualTo(5);
        assertThat(Files.readString(SKILL)).contains("at most five questions in one round");
    }
}
