package io.github.ythibos.edi.web.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.web.hook.MessageNotePlace;

class MoodNoteTest {

    private static final UUID SESSION = UUID.fromString("0c4b1f6e-2a7d-4e39-8b15-9f3e6d2a7c41");

    private final MoodNote note = new MoodNote();

    @Test
    void speaksAfterTheSparkAndBeforeTheReminder() {
        assertThat(note.place()).isGreaterThan(MessageNotePlace.SPARK).isLessThan(MessageNotePlace.REMINDER);
    }

    @Test
    void namesTheMoodAndHowItIsAnsweredWhileTheWorkStaysExact() {
        assertThat(note.lineFor(SESSION, "The kettle fixed itself, I suppose ;)")).contains("The captain is teasing in this message:"
                + " answer the joke or the tease in kind, wherever it fits best in the reply;"
                + " the outcome, consequence and decision keep their order and stay exact.");
    }

    @Test
    void answersAJokeInKindAtEveryHumourLevelWhereverItFits() {
        assertThat(note.lineFor(SESSION, "Give the lamp a pay rise /jk")).hasValueSatisfying(line -> assertThat(line)
                .startsWith("The captain is joking in this message: answer the joke in kind at every humour level")
                .contains("first, woven in, at the end or at several points as the humour level allows"));
    }

    @Test
    void acknowledgesALetDown() {
        assertThat(note.lineFor(SESSION, "The lamp broke again :(")).hasValueSatisfying(line -> assertThat(line)
                .startsWith("The captain is let down in this message: acknowledge the let-down warmly"));
    }

    @Test
    void staysSilentWithoutASignInTheCaptainsOwnWords() {
        assertThat(note.lineFor(SESSION, "Carry on with the lamp.")).isEmpty();
        assertThat(note.lineFor(SESSION, "<pasted_content id=\"1\">\nall green ;)\n</pasted_content id=\"1\">\nCarry on.")).isEmpty();
        assertThat(note.lineFor(SESSION, OperationalText.marked("A worker asks for you ;)"))).isEmpty();
        assertThat(note.lineFor(SESSION, "<task-notification>The lamp is fitted :)</task-notification>")).isEmpty();
    }
}
