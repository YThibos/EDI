package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class MessageNotesTest {

    private static final UUID SESSION = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");

    @Test
    void joinsTheLinesOfTheNotesThatSpeakInTheirPlaceWhateverOrderTheyWereGiven() {
        MessageNotes notes = new MessageNotes(List.of(
                new FixedNote(MessageNotePlace.REMINDER, Optional.of("Third.")),
                new FixedNote(MessageNotePlace.SPARK, Optional.of("First.")),
                new FixedNote(MessageNotePlace.MOOD, Optional.of("Second."))));

        assertThat(notes.forTheCaptainsMessages(SESSION, List.of("A message"))).contains("First.\nSecond.\nThird.");
    }

    @Test
    void skipsTheNotesWithNothingToSay() {
        MessageNotes notes = new MessageNotes(List.of(
                new FixedNote(MessageNotePlace.SPARK, Optional.empty()),
                new FixedNote(MessageNotePlace.MOOD, Optional.of("Only."))));

        assertThat(notes.forTheCaptainsMessages(SESSION, List.of("A message"))).contains("Only.");
    }

    @Test
    void speaksNotAtAllWhenNoNoteSpeaks() {
        MessageNotes notes = new MessageNotes(List.of(new FixedNote(MessageNotePlace.SPARK, Optional.empty())));

        assertThat(notes.forTheCaptainsMessages(SESSION, List.of("A message"))).isEmpty();
    }

    @Test
    void speaksNotAtAllWhenTheCaptainTypedNoMessage() {
        MessageNotes notes = new MessageNotes(List.of(new FixedNote(MessageNotePlace.REMINDER, Optional.of("The levels."))));

        assertThat(notes.forTheCaptainsMessages(SESSION, List.of())).isEmpty();
    }

    @Test
    void actsOnEveryOneOfSeveralMessagesAndGivesTheNotesAboutTheReplyOnceForTheLatest() {
        MessageNotes notes = new MessageNotes(List.of(new EchoingNote(MessageNotePlace.SPARK, true), new EchoingNote(MessageNotePlace.REMINDER, false)));

        assertThat(notes.forTheCaptainsMessages(SESSION, List.of("One", "Two", "Three"))).contains("acted on One\nacted on Two\nacted on Three\ntold of Three");
    }

    @Test
    void asksEachNoteWithTheSessionAndTheMessage() {
        RecordingNote recording = new RecordingNote();

        new MessageNotes(List.of(recording)).forTheCaptainsMessages(SESSION, List.of("Fit the lamp."));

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

    private record EchoingNote(int place, boolean actsOnTheMessage) implements MessageNote {

        @Override
        public Optional<String> lineFor(UUID session, String message) {
            return Optional.of((actsOnTheMessage ? "acted on " : "told of ") + message);
        }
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
