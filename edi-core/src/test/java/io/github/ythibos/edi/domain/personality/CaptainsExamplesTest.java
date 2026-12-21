package io.github.ythibos.edi.domain.personality;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class CaptainsExamplesTest {

    private static final LocalDate KEPT_ON = LocalDate.of(2026, 12, 18);

    @Test
    void keepsAnExampleAfterTheOnesKeptBefore() {
        CaptainsExample lamp = example("The lamp again?", "The lamp, again.", Set.of(Scale.HUMOUR));
        CaptainsExample kettle = example("Kettle on?", "Kettle on.", Set.of(Scale.WARMTH));

        ExampleChange.Kept kept = CaptainsExamples.NONE.keeping(lamp).examples().keeping(kettle);

        assertThat(kept.examples().inOrderKept()).containsExactly(lamp, kettle);
        assertThat(kept.kept()).isEqualTo(kettle);
        assertThat(kept.madeRoom()).isEmpty();
        assertThat(kept.examples().countOf(Scale.HUMOUR)).isOne();
    }

    @Test
    void readsTheMoodFromTheSignsInTheCaptainsLineUnlessOneIsNamed() {
        assertThat(CaptainsExample.kept("Bet the lamp blew because of me ;)", "Only if you wired it.", Set.of(Scale.HUMOUR), Optional.empty(), KEPT_ON)
                .mood()).contains(Mood.TEASING);
        assertThat(CaptainsExample.kept("Bet the lamp blew because of me ;)", "Only if you wired it.", Set.of(Scale.HUMOUR), Optional.of(Mood.CHEEKY),
                KEPT_ON).mood()).contains(Mood.CHEEKY);
        assertThat(CaptainsExample.kept("The lamp is fitted.", "Splendid.", Set.of(Scale.WARMTH), Optional.empty(), KEPT_ON).mood()).isEmpty();
    }

    @Test
    void makesRoomByLettingTheOldestExampleOfAFullTraitGo() {
        CaptainsExamples full = examplesOf(CaptainsExamples.MOST_PER_TRAIT, Set.of(Scale.HUMOUR));
        CaptainsExample oldest = full.inOrderKept().getFirst();
        CaptainsExample newest = example("A fresh one", "A fresh reply", Set.of(Scale.HUMOUR, Scale.WARMTH));

        ExampleChange.Kept kept = full.keeping(newest);

        assertThat(kept.madeRoom()).containsExactly(new ExampleChange.MadeRoom(Scale.HUMOUR, oldest));
        assertThat(kept.examples().countOf(Scale.HUMOUR)).isEqualTo(CaptainsExamples.MOST_PER_TRAIT);
        assertThat(kept.examples().countOf(Scale.WARMTH)).isOne();
        assertThat(kept.examples().inOrderKept()).doesNotContain(oldest).endsWith(newest);
    }

    @Test
    void keepsTwentyExamplesForEachTraitSoATraitFillsWithoutTouchingTheOthers() {
        CaptainsExamples humour = examplesOf(CaptainsExamples.MOST_PER_TRAIT, Set.of(Scale.HUMOUR));

        ExampleChange.Kept kept = humour.keeping(example("Warm words", "Warm reply", Set.of(Scale.WARMTH)));

        assertThat(kept.madeRoom()).isEmpty();
        assertThat(kept.examples().inOrderKept()).hasSize(CaptainsExamples.MOST_PER_TRAIT + 1);
    }

    @Test
    void refusesToKeepTheSameExchangeTwice() {
        CaptainsExamples examples = CaptainsExamples.NONE.keeping(example("The lamp again?", "The lamp, again.", Set.of(Scale.HUMOUR))).examples();

        assertThatThrownBy(() -> examples.keeping(example("The lamp again?", "The lamp, again.", Set.of(Scale.WARMTH))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("This exchange is kept already, as example 1.");
    }

    @Test
    void forgetsAnExampleByItsNumber() {
        CaptainsExamples examples = examplesOf(3, Set.of(Scale.DEPTH));

        ExampleChange.Forgotten forgotten = examples.forgetting(2);

        assertThat(forgotten.forgotten()).isEqualTo(examples.inOrderKept().get(1));
        assertThat(forgotten.examples().inOrderKept()).containsExactly(examples.inOrderKept().getFirst(), examples.inOrderKept().getLast());
    }

    @Test
    void refusesToForgetAnExampleThatIsNotKept() {
        assertThatThrownBy(() -> examplesOf(3, Set.of(Scale.DEPTH)).forgetting(4)).hasMessage("There is no example 4; the examples run from 1 to 3.");
        assertThatThrownBy(() -> examplesOf(3, Set.of(Scale.DEPTH)).forgetting(0)).hasMessage("There is no example 0; the examples run from 1 to 3.");
        assertThatThrownBy(() -> CaptainsExamples.NONE.forgetting(1))
                .hasMessage("No example of the captain's is kept, so there is no example 1 to forget.");
    }

    @Test
    void refusesAnExampleWithoutTheCaptainsLineTheReplyOrATrait() {
        assertThatThrownBy(() -> example(" ", "A reply", Set.of(Scale.HUMOUR))).hasMessage("An example holds the captain's line.");
        assertThatThrownBy(() -> example("A line", null, Set.of(Scale.HUMOUR))).hasMessage("An example holds the reply that fit the captain's line.");
        assertThatThrownBy(() -> example("A line", "A reply", Set.of())).hasMessage("An example shows at least one trait, such as humour.");
    }

    @Test
    void showsAnExampleOfTheMessagesMoodTakingThemInTurnByTheMessagesNumber() {
        CaptainsExample firstTease = moodExample("Tease one ;)", Mood.TEASING);
        CaptainsExample secondTease = moodExample("Tease two ;)", Mood.TEASING);
        CaptainsExamples examples = new CaptainsExamples(List.of(firstTease, moodExample("Sigh :(", Mood.LET_DOWN), secondTease));

        assertThat(examples.shownOn(1, Optional.of(Mood.TEASING))).contains(new ExampleShown.OfTheMood(Mood.TEASING, firstTease));
        assertThat(examples.shownOn(2, Optional.of(Mood.TEASING))).contains(new ExampleShown.OfTheMood(Mood.TEASING, secondTease));
        assertThat(examples.shownOn(3, Optional.of(Mood.TEASING))).contains(new ExampleShown.OfTheMood(Mood.TEASING, firstTease));
    }

    @Test
    void showsNothingOnAMessageWhoseMoodHasNoExampleUnlessItIsTheTurnOfATrait() {
        CaptainsExamples examples = new CaptainsExamples(List.of(moodExample("Tease ;)", Mood.TEASING)));

        assertThat(examples.shownOn(3, Optional.of(Mood.SAD))).isEmpty();
        assertThat(examples.shownOn(8, Optional.of(Mood.SAD))).hasValueSatisfying(shown -> assertThat(shown).isInstanceOf(ExampleShown.OfTheTrait.class));
    }

    @Test
    void showsOneOnEveryEighthMessageTakingTheTraitsAndTheirExamplesInTurn() {
        CaptainsExample firstHumour = example("Humour one", "Reply one", Set.of(Scale.HUMOUR));
        CaptainsExample warmth = example("Warmth", "Reply two", Set.of(Scale.WARMTH));
        CaptainsExample secondHumour = example("Humour two", "Reply three", Set.of(Scale.HUMOUR));
        CaptainsExamples examples = new CaptainsExamples(List.of(firstHumour, warmth, secondHumour));

        assertThat(IntStream.rangeClosed(1, 7).mapToObj(message -> examples.shownOn(message, Optional.empty()))).allMatch(Optional::isEmpty);
        assertThat(IntStream.of(8, 16, 24, 32, 40).mapToObj(message -> examples.shownOn(message, Optional.empty()).orElseThrow()).toList())
                .containsExactly(
                        new ExampleShown.OfTheTrait(Scale.HUMOUR, firstHumour),
                        new ExampleShown.OfTheTrait(Scale.WARMTH, warmth),
                        new ExampleShown.OfTheTrait(Scale.HUMOUR, secondHumour),
                        new ExampleShown.OfTheTrait(Scale.WARMTH, warmth),
                        new ExampleShown.OfTheTrait(Scale.HUMOUR, firstHumour));
    }

    @Test
    void showsNothingWhileNoExampleIsKept() {
        assertThat(CaptainsExamples.NONE.shownOn(8, Optional.of(Mood.TEASING))).isEmpty();
    }

    private static CaptainsExample example(String said, String fit, Set<Scale> traits) {
        return new CaptainsExample(said, fit, traits, Optional.empty(), KEPT_ON);
    }

    private static CaptainsExample moodExample(String said, Mood mood) {
        return new CaptainsExample(said, "A reply in kind", Set.of(Scale.HUMOUR), Optional.of(mood), KEPT_ON);
    }

    private static CaptainsExamples examplesOf(int count, Set<Scale> traits) {
        List<CaptainsExample> examples = new ArrayList<>();
        IntStream.rangeClosed(1, count).forEach(number -> examples.add(example("Line " + number, "Reply " + number, traits)));
        return new CaptainsExamples(examples);
    }
}
