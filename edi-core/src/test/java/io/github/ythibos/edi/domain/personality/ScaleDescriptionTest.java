package io.github.ythibos.edi.domain.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class ScaleDescriptionTest {

    private static final String CHANGE_OPENS = "⟦";
    private static final String CHANGE_CLOSES = "⟧";

    @Test
    void describesEveryLevelOfEveryScaleInOrderWithItsWordsExampleAndChange() {
        for (Scale scale : Scale.values()) {
            assertThat(scale.description().slot()).as(scale.word()).isNotBlank();
            assertThat(scale.description().levels()).as(scale.word())
                    .extracting(LevelDescription::level).containsExactlyElementsOf(IntStream.rangeClosed(1, 5).mapToObj(Level::of).toList());
            assertThat(scale.description().levels()).as(scale.word())
                    .allSatisfy(level -> assertThat(level.words() + level.example() + level.change()).doesNotContain("\n", " - ", "—"))
                    .allSatisfy(level -> assertThat(level.words()).isNotBlank())
                    .allSatisfy(level -> assertThat(level.change()).endsWith("."));
        }
    }

    @Test
    void marksInEachExampleWhatDiffersFromTheMiddle() {
        assertThat(Arrays.stream(Scale.values()).map(scale -> scale.description().levels().get(2).example())).noneMatch(example -> example.contains(CHANGE_OPENS));
        assertThat(Arrays.stream(Scale.values()).flatMap(scale -> scale.description().levels().stream()).map(LevelDescription::example))
                .allSatisfy(example -> assertThat(example.split(CHANGE_OPENS, -1)).hasSameSizeAs(example.split(CHANGE_CLOSES, -1)));
        assertThat(Scale.FORMALITY.description().levels().get(4).example()).isEqualTo("⟦Commander,⟧ the stardate header is ⟦complete and awaits⟧ your review: <link>.");
    }

    @Test
    void bringsTheEmoticonFromHumourTwoAndTheAsciiArtFromHumourFour() {
        assertThat(Scale.HUMOUR.description().levels()).extracting(LevelDescription::words).satisfiesExactly(
                one -> assertThat(one).startsWith("no jokes of my own;").contains("answered in kind"),
                two -> assertThat(two).contains("an emoticon now and then"),
                three -> assertThat(three).contains("an emoticon now and then"),
                four -> assertThat(four).contains("ASCII art"),
                five -> assertThat(five).startsWith("deliberately too much"));
    }

    @Test
    void findsTheDescriptionOfEachLevel() {
        for (Scale scale : Scale.values()) {
            IntStream.rangeClosed(1, 5).forEach(level -> assertThat(scale.description().at(Level.of(level)).level()).isEqualTo(Level.of(level)));
        }
        assertThat(Scale.DEPTH.description().at(Level.of(4)).words()).isEqualTo("the figures behind each check");
    }

    @Test
    void saysAnExampleWithoutTheMarks() {
        LevelDescription formalityFive = Scale.FORMALITY.description().at(Level.of(5));

        assertThat(formalityFive.exampleAsSaid()).isEqualTo("Commander, the stardate header is complete and awaits your review: <link>.");
    }
}
