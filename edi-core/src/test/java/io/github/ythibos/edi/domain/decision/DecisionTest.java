package io.github.ythibos.edi.domain.decision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.task.HoldKind;
import io.github.ythibos.edi.domain.task.HoldUntil;
import io.github.ythibos.edi.domain.task.TaskId;

class DecisionTest {

    private static final Instant AT = Instant.parse("2026-10-15T09:00:00Z");
    private static final DecisionNumber D58 = new DecisionNumber(58);
    private static final OptionKey A = new OptionKey('A');
    private static final OptionKey B = new OptionKey('B');

    @Test
    void opensWhenRaisedAndHoldsItsTaskUntilTheCaptainsWord() {
        Decision decision = Decision.raised(D58, new TaskId("lamp-choice"), card("Which lamp?"), AT);

        assertThat(decision.isOpen()).isTrue();
        assertThat(decision.holdOnItsTask().kind()).isEqualTo(HoldKind.DECISION);
        assertThat(decision.holdOnItsTask().reason()).isEqualTo("D58 waits for its answer");
        assertThat(decision.holdOnItsTask().since()).isEqualTo(AT);
        assertThat(decision.holdOnItsTask().until()).isEqualTo(HoldUntil.captainsWord());
    }

    @Test
    void keepsItsNumberWhenRaisedAgainWhileOpen() {
        Decision open = Decision.raised(D58, new TaskId("lamp-choice"), card("Which lamp?"), AT);

        Decision again = open.reraised(card("Which lamp, now?"), AT.plusSeconds(60));

        assertThat(again.number()).isEqualTo(D58);
        assertThat(again.isOpen()).isTrue();
        assertThat(again.card().title()).isEqualTo("Which lamp, now?");
    }

    @Test
    void neverRewritesTheCardTheCaptainAnswered() {
        Decision answered = Decision.raised(D58, new TaskId("lamp-choice"), card("Which lamp?"), AT).answered(answer("D58 A", A));

        assertThatThrownBy(() -> answered.reraised(card("Which lamp, now?"), AT.plusSeconds(60))).isInstanceOf(Refusal.class)
                .hasMessage("D58 is already answered: \"D58 A\"; a new card on lamp-choice is a new decision with its own number.");
    }

    @Test
    void takesOneAnswer() {
        Decision answered = Decision.raised(D58, new TaskId("lamp-choice"), card("Which lamp?"), AT).answered(answer("D58 A", A));

        assertThat(answered.isOpen()).isFalse();
        assertThatThrownBy(() -> answered.answered(answer("again", B))).isInstanceOf(Refusal.class).hasMessage("D58 is already answered: \"D58 A\"");
    }

    @Test
    void takesOnlyAnOptionItsCardOffers() {
        Decision open = Decision.raised(D58, new TaskId("lamp-choice"), card("Which lamp?"), AT);

        assertThatIllegalArgumentException().isThrownBy(() -> open.answered(answer("D58 C", new OptionKey('C')))).withMessage("D58 offers no option C.");
        assertThat(open.answered(answer("later, after the storm", null)).answer().choosesAnOption()).isFalse();
    }

    @Test
    void readsDecisionNumbersAndOptionKeys() {
        assertThat(DecisionNumber.parse("D58")).isEqualTo(D58);
        assertThat(D58).hasToString("D58");
        assertThat(DecisionNumber.isWritten("D")).isFalse();
        assertThat(DecisionNumber.isWritten("d58")).isFalse();
        assertThat(DecisionNumber.isWritten("D5x")).isFalse();
        assertThatIllegalArgumentException().isThrownBy(() -> new DecisionNumber(0));
        assertThat(OptionKey.parse("B")).isEqualTo(B);
        assertThatIllegalArgumentException().isThrownBy(() -> OptionKey.parse("AB"));
        assertThatIllegalArgumentException().isThrownBy(() -> OptionKey.parse("a"));
    }

    @Test
    void readsAReferenceAsADecisionNumberOrATaskId() {
        assertThat(TaskReference.parse("D58")).isEqualTo(new TaskReference.ByDecision(D58));
        assertThat(TaskReference.parse("lamp-choice")).isEqualTo(new TaskReference.ById(new TaskId("lamp-choice")));
    }

    @Test
    void needsACompleteCard() {
        List<DecisionOption> options = List.of(new DecisionOption(A, "LED"), new DecisionOption(B, "Oil"));
        Recommendation recommendA = new Recommendation(A, "lasts longer");

        assertThatIllegalArgumentException().isThrownBy(() -> new DecisionCard(" ", "", options, recommendA));
        assertThatIllegalArgumentException().isThrownBy(() -> new DecisionCard("Lamp?", "", List.of(), recommendA));
        assertThatIllegalArgumentException().isThrownBy(() -> new DecisionCard("Lamp?", "", List.of(options.getFirst(), options.getFirst()), recommendA));
        assertThatIllegalArgumentException().isThrownBy(() -> new DecisionCard("Lamp?", "", options, new Recommendation(new OptionKey('C'), "why")))
                .withMessage("The card recommends option C, which it does not offer.");
        assertThatIllegalArgumentException().isThrownBy(() -> new Recommendation(A, " "));
        assertThatIllegalArgumentException().isThrownBy(() -> new DecisionOption(A, ""));
    }

    @Test
    void recordsTheCaptainsWordsExactly() {
        assertThat(answer("  D58,  A \n", A).verbatim()).isEqualTo("  D58,  A \n");
        assertThatIllegalArgumentException().isThrownBy(() -> answer(" \n ", A));
    }

    @Test
    void namesTheOtherDecisionsItsCardAndItsChosenOptionNameButNotAnUnchosenOptionOrItself() {
        DecisionCard card = new DecisionCard("Which lamp, after D12?", "D58 follows D13 and D12.",
                List.of(new DecisionOption(A, "Take over D14"), new DecisionOption(B, "Wait for D15")), new Recommendation(A, "D16 asked for it"));

        Decision answered = Decision.raised(D58, new TaskId("lamp-choice"), card, AT).answered(answer("D58 A", A));

        assertThat(answered.othersItsAnswerNames()).extracting(DecisionNumber::toString).containsExactly("D12", "D13", "D16", "D14");
    }

    @Test
    void closesAsOvertakenByAnotherDecisionOnlyWithNoOptionChosen() {
        Decision open = Decision.raised(D58, new TaskId("lamp-choice"), card("Which lamp?"), AT);

        Decision closed = open.answered(new CaptainAnswer("D59 settles it", null, "", AT, AnswerChannel.CHAT, new DecisionNumber(59)));

        assertThat(closed.isOpen()).isFalse();
        assertThat(closed.answer().closesAsOvertaken()).isTrue();
        assertThat(closed.answerForItsWorker()).isEqualTo("Answer to D58 Which lamp?\nClosed as overtaken by D59\nThe captain's words: \"D59 settles it\"");
        assertThatThrownBy(() -> open.answered(new CaptainAnswer("itself", null, "", AT, AnswerChannel.CHAT, D58))).isInstanceOf(Refusal.class)
                .hasMessage("D58 cannot be overtaken by itself; name the decision whose answer settled it.");
        assertThatIllegalArgumentException().isThrownBy(() -> new CaptainAnswer("both", A, "", AT, AnswerChannel.CHAT, new DecisionNumber(59)))
                .withMessage("A decision closed as overtaken by D59 chooses none of its options.");
    }

    private static DecisionCard card(String title) {
        return new DecisionCard(title, "", List.of(new DecisionOption(A, "LED"), new DecisionOption(B, "Oil")), new Recommendation(A, "lasts longer"));
    }

    private static CaptainAnswer answer(String verbatim, OptionKey option) {
        return new CaptainAnswer(verbatim, option, "", AT, AnswerChannel.CHAT);
    }
}
