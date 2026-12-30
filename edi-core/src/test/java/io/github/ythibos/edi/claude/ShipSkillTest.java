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
}
