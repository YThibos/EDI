package io.github.ythibos.edi.domain.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.Cards;

class BoardTest {

    private static final Instant ARMED = Instant.parse("2026-10-17T09:00:00Z");
    private static final Instant ANSWERED = ARMED.plusSeconds(600);
    private static final DecisionNumber D58 = new DecisionNumber(58);
    private static final DecisionNumber D59 = new DecisionNumber(59);
    private static final String SPARE_BULBS = "spare-bulbs";
    private static final Function<DecisionNumber, DecisionCard> LAMP_CARDS = _ -> Cards.card("Which lamp?");

    private final Board board = new Board(new BoardId(4), new TaskId("lantern-research"), "/home/user/.edi/data/tasks/lantern-research/board.html",
            BoardRounds.LINK, List.of(BoardBinding.byNumber(D58), new BoardBinding(D59, SPARE_BULBS)), 0, 2, ARMED, null, null);

    @Test
    void waitsOnTheCaptainWhileARoundHoldsQuestionsAndAgainOnceANewRoundIsPosted() {
        Board answered = board.answeredOnceMore();
        Board postedAgain = answered.posted(BoardRounds.asking(1, D59));

        assertThat(board.waitsOnTheCaptain()).isTrue();
        assertThat(answered.waitsOnTheCaptain()).isFalse();
        assertThat(postedAgain.waitsOnTheCaptain()).isTrue();
        assertThat(postedAgain.openQuestions()).isEqualTo(1);
        assertThat(postedAgain.bound()).containsExactly(D59);
        assertThat(board.ended(ANSWERED).waitsOnTheCaptain()).isFalse();
        assertThat(board.retired(ANSWERED).waitsOnTheCaptain()).isFalse();
    }

    @Test
    void refusesARoundWithoutAWebLinkOrWithNothingToAsk() {
        assertThatThrownBy(() -> new BoardRound("/tmp/board.html", 2, List.of())).isInstanceOf(Refusal.class)
                .hasMessageContaining("names the web link the captain opens the board at");
        assertThatThrownBy(() -> new BoardRound(null, 2, List.of())).isInstanceOf(Refusal.class);
        assertThatThrownBy(() -> new BoardRound(BoardRounds.LINK, -1, List.of(BoardBinding.byNumber(D58)))).isInstanceOf(Refusal.class)
                .hasMessage("A board round counts its questions from 0, not -1.");
        assertThatThrownBy(() -> new BoardRound(BoardRounds.LINK, 0, List.of())).isInstanceOf(Refusal.class)
                .hasMessage("A board round puts a question or a decision before the captain; this one counts no question, binds no decision and "
                        + "carries no card.");
    }

    @Test
    void bindsTheCardItCarriesOnceItIsRaisedUnderTheQuestionThatAnswersIt() {
        BoardRound carrying = new BoardRound(BoardRounds.LINK, 0, List.of(BoardBinding.byNumber(D58)), new BoardCard(SPARE_BULBS, Cards.card("Spares?")));

        BoardRound raised = carrying.withItsCardRaisedAs(D59);

        assertThat(raised.carriedCard()).isEmpty();
        assertThat(raised.bindings()).containsExactly(BoardBinding.byNumber(D58), new BoardBinding(D59, SPARE_BULBS));
        assertThatThrownBy(() -> new BoardCard(" ", Cards.card("Spares?"))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("A decision card on a board names the board question that answers it");
    }

    @Test
    void countsNoQuestionOfItsOwnForARoundThatAsksOnlyItsBoundDecisions() {
        Board boundOnly = board.answeredOnceMore().posted(BoardRounds.asking(0, D58, D59));

        assertThat(boundOnly.waitsOnTheCaptain()).isFalse();
        assertThat(boundOnly.bound()).containsExactly(D58, D59);
    }

    @Test
    void readsAnAnswerFromTheContextDataTheBoardSent() {
        BoardPrompt choice = prompt("D58: option=A; note: LED", Map.of("decision", "D58", "option", "A"));

        assertThat(board.answeredOnceMore().answersIn(round(choice), LAMP_CARDS, ANSWERED))
                .containsExactly(new BoardAnswer(board.id(), 1, D58, "D58: option=A; note: LED", new OptionKey('A'), null, ANSWERED, null, null));
    }

    @Test
    void readsTheAnswerToTheQuestionACardWasRaisedForAsLavishSendsIt() {
        BoardPrompt choice = prompt("Spare bulbs decision: option B", Map.of("question", SPARE_BULBS, "answer", "B", "note", ""));
        BoardPrompt otherQuestion = prompt("Deck colour: option A", Map.of("question", "deck-colour", "answer", "A"));

        assertThat(board.answeredOnceMore().answersIn(round(choice, otherQuestion), LAMP_CARDS, ANSWERED))
                .containsExactly(new BoardAnswer(board.id(), 1, D59, "Spare bulbs decision: option B", new OptionKey('B'), null, ANSWERED, null, null));
    }

    @Test
    void readsAnAnswerTheCaptainTypedTheWayHeAnswersInChat() {
        BoardPrompt typed = prompt("D59 B, and write down why", Map.of());
        BoardPrompt wordsOnly = prompt("D58: keep both until the spring", Map.of());

        assertThat(board.answeredOnceMore().answersIn(round(typed, wordsOnly), LAMP_CARDS, ANSWERED))
                .extracting(BoardAnswer::decision, BoardAnswer::option, BoardAnswer::verbatim)
                .containsExactly(
                        tuple(D59, new OptionKey('B'), "D59 B, and write down why"),
                        tuple(D58, null, "D58: keep both until the spring"));
    }

    @Test
    void takesALetterForAnOptionOnlyWhenTheCardOffersItAndItStandsAlone() {
        assertThat(optionTypedIn("D58 B")).contains(new OptionKey('B'));
        assertThat(optionTypedIn("D58 B, simpler")).contains(new OptionKey('B'));
        assertThat(optionTypedIn("D58 (B) it is")).contains(new OptionKey('B'));
        assertThat(optionTypedIn("D58 I prefer B, it is simpler")).isEmpty();
        assertThat(optionTypedIn("D58 A lot hinges on cost, go with C")).isEmpty();
        assertThat(optionTypedIn("D58 C.")).isEmpty();
    }

    @Test
    void readsWordsThatChooseNoOptionAsAnAnswerThatChoosesNone() {
        BoardPrompt pronoun = prompt("D58 I prefer B, it is simpler", Map.of());

        assertThat(board.answeredOnceMore().answersIn(round(pronoun), LAMP_CARDS, ANSWERED))
                .extracting(BoardAnswer::decision, BoardAnswer::option, BoardAnswer::verbatim)
                .containsExactly(tuple(D58, null, "D58 I prefer B, it is simpler"));
    }

    @Test
    void readsTheDecisionThatOvertakesTheBoundOneFromTheContextOfTheChoiceThatClosesIt() {
        BoardPrompt closing = prompt("Close D58 as overtaken: yes", Map.of("decision", "D58", "overtakenBy", " D59 "));
        BoardPrompt notANumber = prompt("Close D58 as overtaken: yes", Map.of("decision", "D58", "overtakenBy", "the spare bulbs one"));

        assertThat(board.answeredOnceMore().answersIn(round(closing), LAMP_CARDS, ANSWERED))
                .extracting(BoardAnswer::decision, BoardAnswer::option, BoardAnswer::overtakenBy)
                .containsExactly(tuple(D58, null, D59));
        assertThat(board.answeredOnceMore().answersIn(round(notANumber), LAMP_CARDS, ANSWERED))
                .extracting(BoardAnswer::overtakenBy)
                .containsOnlyNulls();
    }

    @Test
    void refusesToCloseItsDecisionWithAnAnswerThatChoosesNoOptionAndNamesNoOvertaker() {
        BoardAnswer wordsOnly = board.answeredOnceMore().answersIn(round(prompt("D58 No, keep it open", Map.of())), LAMP_CARDS, ANSWERED).getFirst();

        assertThatThrownBy(wordsOnly::requireAClosingChoice).isInstanceOf(Refusal.class)
                .hasMessage("D58 was not closed: the board's answer chose none of its options and named no decision that overtook it; the primary "
                        + "reads the captain's words and answers D58, closes it as overtaken or keeps it in the chat.");
    }

    @Test
    void ignoresDecisionsTheBoardWasNotArmedToAnswerAndPromptsThatNameNone() {
        BoardPrompt unbound = prompt("D60 A", Map.of());
        BoardPrompt annotation = prompt("The glow is too faint", Map.of());

        assertThat(board.answeredOnceMore().answersIn(round(unbound, annotation), LAMP_CARDS, ANSWERED)).isEmpty();
    }

    @Test
    void takesTheCaptainsLatestWordWhenARoundAnswersADecisionTwice() {
        BoardPrompt first = prompt("D58 A", Map.of());
        BoardPrompt changedMind = prompt("D58 B, on second thought", Map.of());

        assertThat(board.answeredOnceMore().answersIn(round(first, changedMind), LAMP_CARDS, ANSWERED))
                .singleElement()
                .satisfies(answer -> assertThat(answer.option()).isEqualTo(new OptionKey('B')));
    }

    @Test
    void countsItsRoundsAndRefusesMoreOnceItsSessionEnded() {
        Board ended = board.answeredOnceMore().answeredOnceMore().ended(ANSWERED);

        assertThat(ended.rounds()).isEqualTo(2);
        assertThat(ended.isListening()).isFalse();
        assertThatThrownBy(ended::answeredOnceMore).isInstanceOf(Refusal.class).hasMessageContaining("no longer listens");
        assertThat(ended.retired(ANSWERED).retiredAt()).isEqualTo(ANSWERED);
    }

    @Test
    void namesItsListenerAfterItsTaskAndNumber() {
        assertThat(board.listener()).isEqualTo("edi:lantern-research#4");
    }

    private static Optional<OptionKey> optionTypedIn(String words) {
        return prompt(words, Map.of()).optionChosen(Cards.card("Which lamp?"));
    }

    private static BoardPrompt prompt(String words, Map<String, String> context) {
        return new BoardPrompt("1", "choice", words, words, "section#s1 > form", context, List.of());
    }

    private static BoardFeedback.Answered round(BoardPrompt... prompts) {
        return new BoardFeedback.Answered(List.of(prompts), false);
    }
}
