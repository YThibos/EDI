package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.RecordedSource;

class MessageNotesTest {

    private static final UUID SESSION = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");

    @Test
    void joinsTheLinesOfTheNotesThatSpeakInTheirPlaceWhateverOrderTheyWereGiven() {
        MessageNotes notes = new MessageNotes(List.of(
                new FixedNote(MessageNotePlace.REMINDER, Optional.of("Third.")),
                new FixedNote(MessageNotePlace.SPARK, Optional.of("First.")),
                new FixedNote(MessageNotePlace.MOOD, Optional.of("Second."))));

        assertThat(notes.forTheCaptainsMessage(SESSION, typed("A message"))).contains("First.\nSecond.\nThird.");
    }

    @ParameterizedTest
    @EnumSource(value = RecordedSource.class, names = { "TYPED_BY_A_PERSON" }, mode = EnumSource.Mode.EXCLUDE)
    void asksNoNoteAboutAPromptThatIsNotRecordedAsTypedByAPerson(RecordedSource source) {
        MessageNotes notes = new MessageNotes(List.of(new FixedNote(MessageNotePlace.SPARK, Optional.of("A spark was caught.")),
                new FixedNote(MessageNotePlace.REMINDER, Optional.of("The levels."))));

        assertThat(notes.forTheCaptainsMessage(SESSION, new Prompt("Spark: drop fit-lamp ;)", source))).isEmpty();
    }

    @Test
    void skipsTheNotesWithNothingToSay() {
        MessageNotes notes = new MessageNotes(List.of(
                new FixedNote(MessageNotePlace.SPARK, Optional.empty()),
                new FixedNote(MessageNotePlace.MOOD, Optional.of("Only."))));

        assertThat(notes.forTheCaptainsMessage(SESSION, typed("A message"))).contains("Only.");
    }

    @Test
    void speaksNotAtAllWhenNoNoteSpeaks() {
        MessageNotes notes = new MessageNotes(List.of(new FixedNote(MessageNotePlace.SPARK, Optional.empty())));

        assertThat(notes.forTheCaptainsMessage(SESSION, typed("A message"))).isEmpty();
    }

    @Test
    void asksEachNoteWithTheSessionAndTheMessage() {
        RecordingNote recording = new RecordingNote();

        new MessageNotes(List.of(recording)).forTheCaptainsMessage(SESSION, typed("Fit the lamp."));

        assertThat(recording.asked).containsExactly(SESSION + " Fit the lamp.");
    }

    @Test
    void placesTheTakenBackMessagesBeforeTheSparkBeforeTheMoodBeforeTheReminderBeforeTheExample() {
        assertThat(List.of(MessageNotePlace.DISOWNED, MessageNotePlace.SPARK, MessageNotePlace.MOOD, MessageNotePlace.REMINDER, MessageNotePlace.EXAMPLE))
                .isSorted()
                .doesNotHaveDuplicates();
    }

    private record FixedNote(int place, Optional<String> line) implements MessageNote {

        @Override
        public Optional<String> lineFor(UUID session, String message) {
            return line;
        }
    }

    private static Prompt typed(String text) {
        return new Prompt(text, RecordedSource.TYPED_BY_A_PERSON);
    }

    private static final class RecordingNote implements MessageNote {

        private final List<String> asked = new ArrayList<>();

        @Override
        public int place() {
            return MessageNotePlace.SPARK;
        }

        @Override
        public Optional<String> lineFor(UUID session, String message) {
            asked.add(session + " " + message);
            return Optional.empty();
        }
    }
}
