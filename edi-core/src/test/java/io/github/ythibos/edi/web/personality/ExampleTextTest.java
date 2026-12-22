package io.github.ythibos.edi.web.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.personality.CaptainsExample;
import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.personality.Scale;

class ExampleTextTest {

    private static final LocalDate KEPT_ON = LocalDate.of(2026, 12, 18);
    private static final CaptainsExample LAMP = new CaptainsExample("The lamp again? ;)", "The lamp, again.", Set.of(Scale.HUMOUR),
            Optional.of(Mood.TEASING), KEPT_ON);
    private static final CaptainsExample KETTLE = new CaptainsExample("Kettle on?", "Kettle on, and the brass polished.",
            Set.of(Scale.WARMTH, Scale.INITIATIVE, Scale.DEPTH), Optional.empty(), KEPT_ON);

    private final ExampleChangeText change = new ExampleChangeText();
    private final CaptainsExamplesText list = new CaptainsExamplesText();

    @Test
    void tellsTheTraitAndItsCountOfAKeptExample() {
        assertThat(change.text(CaptainsExamples.NONE.keeping(LAMP))).isEqualTo("Kept as a humour example, 1 of 20.\n");
    }

    @Test
    void tellsEachTraitAndItsCountOfAnExampleOfSeveralTraits() {
        assertThat(change.text(new CaptainsExamples(List.of(LAMP)).keeping(KETTLE)))
                .isEqualTo("Kept as a warmth, initiative and depth example: warmth 1 of 20, initiative 1 of 20, depth 1 of 20.\n");
    }

    @Test
    void tellsWhichExampleMadeRoomWhenATraitWasFull() {
        List<CaptainsExample> full = new ArrayList<>();
        IntStream.rangeClosed(1, CaptainsExamples.MOST_PER_TRAIT)
                .forEach(number -> full.add(new CaptainsExample("Line " + number, "Reply " + number, Set.of(Scale.HUMOUR), Optional.empty(),
                        LocalDate.of(2026, 11, number))));

        assertThat(change.text(new CaptainsExamples(full).keeping(LAMP)))
                .isEqualTo("Kept as a humour example, 20 of 20. To make room, the oldest humour example went: \"Line 1\", kept on 2026-11-01.\n");
    }

    @Test
    void tellsTheForgottenExampleAndTheCountsLeft() {
        assertThat(change.text(new CaptainsExamples(List.of(LAMP, KETTLE)).forgetting(1))).isEqualTo("Forgot example 1, \"The lamp again? ;)\": humour 0 of 20.\n");
    }

    @Test
    void listsTheExamplesNumberedWithTheirTraitsMoodAndDayAndTheCountPerTrait() {
        assertThat(list.text(new CaptainsExamples(List.of(LAMP, KETTLE)))).isEqualTo("""
                The captain's examples (2)
                1. humour, teasing, kept on 2026-12-18
                   said: "The lamp again? ;)"
                   fit: "The lamp, again."
                2. warmth, initiative and depth, kept on 2026-12-18
                   said: "Kettle on?"
                   fit: "Kettle on, and the brass polished."
                Per trait, of 20 each: humour 1, warmth 1, initiative 1, depth 1.
                """);
    }

    @Test
    void saysSoWhenNoExampleIsKept() {
        assertThat(list.text(CaptainsExamples.NONE)).isEqualTo("No example of the captain's is kept yet.\n");
    }
}
