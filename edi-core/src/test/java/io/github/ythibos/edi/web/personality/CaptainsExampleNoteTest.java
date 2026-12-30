package io.github.ythibos.edi.web.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.testing.PromptShapes;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.web.hook.MessageNotePlace;

class CaptainsExampleNoteTest {

    private static final UUID SESSION = UUID.fromString("5d2c7a91-8e4f-4b06-a3d1-6f9b2e0c7a58");
    private static final String TWO_EXAMPLES = """
            edi-personality:
              humour: 4
              examples:
                - said: The lamp again? ;)
                  fit: "The lamp, again. It has a fan club."
                  traits: [humour]
                  mood: teasing
                  added: 2026-12-17
                - said: Kettle on?
                  fit: "Kettle on, and the brass polished."
                  traits: [warmth]
                  added: 2026-12-18
            """;

    @TempDir
    private Path directory;

    private TestHome home;
    private CaptainsExampleNote note;

    @BeforeEach
    void openAHome() throws IOException {
        home = TestHome.in(directory).writing("config/personal.yaml", TWO_EXAMPLES);
        note = new CaptainsExampleNote(home.exampleQuery());
    }

    @Test
    void speaksLastInTheChain() {
        assertThat(note.place()).isGreaterThan(MessageNotePlace.REMINDER);
    }

    @Test
    void showsAnExampleOfTheMessagesMoodAsARegisterAndNeverAScript() {
        Optional<String> line = noteOnTheCaptainsMessage("Is the lamp sulking again? ;)");

        assertThat(line).contains("One of the captain's own exchanges in this mood, a register to match and never a line to repeat:"
                + " the captain wrote \"The lamp again? ;)\", and this fit: \"The lamp, again. It has a fan club.\".");
    }

    @Test
    void showsOneOnEveryEighthTypedMessageTakingTheTraitsInTurn() {
        IntStream.rangeClosed(1, 7).forEach(message -> assertThat(noteOnTheCaptainsMessage("Carry on with the lamp.")).isEmpty());

        assertThat(noteOnTheCaptainsMessage("Carry on with the lamp.")).hasValueSatisfying(line -> assertThat(line)
                .startsWith("One of the captain's own exchanges that shows your humour, a register to match")
                .contains("\"The lamp again? ;)\""));
        IntStream.rangeClosed(9, 15).forEach(message -> noteOnTheCaptainsMessage("Carry on with the lamp."));
        assertThat(noteOnTheCaptainsMessage("Carry on with the lamp.")).hasValueSatisfying(line -> assertThat(line)
                .startsWith("One of the captain's own exchanges that shows your warmth")
                .contains("\"Kettle on?\""));
    }

    @Test
    void staysSilentWithoutAnExampleToShow() throws IOException {
        home.writing("config/personal.yaml", "edi-personality:\n  humour: 4\n");

        assertThat(noteOnTheCaptainsMessage("Is the lamp sulking again? ;)")).isEmpty();
    }

    @Test
    void staysSilentOnANoticeOfABackgroundJobAndOnAnOperationalNote() {
        assertThat(note.lineFor(SESSION, "<task-notification>The lamp is fitted ;)</task-notification>")).isEmpty();
        assertThat(note.lineFor(SESSION, OperationalText.marked("A worker asks for you ;)"))).isEmpty();
    }

    @Test
    void staysSilentOnASubagentsReportAnotherSessionsMessageAndAContinuationAfterAUsageLimit() {
        assertThat(note.lineFor(SESSION, PromptShapes.SUBAGENT_REPORT + " ;)")).isEmpty();
        assertThat(note.lineFor(SESSION, PromptShapes.ANOTHER_SESSIONS_MESSAGE + " ;)")).isEmpty();
        assertThat(note.lineFor(SESSION, PromptShapes.USAGE_LIMIT_CONTINUATION + " ;)")).isEmpty();
    }

    @Test
    void namesTheRefusalWhenTheExamplesCannotBeRead() throws IOException {
        home.writing("config/personal.yaml", "edi-personality:\n  humour: 4\n  examples: the lamp\n");

        assertThat(noteOnTheCaptainsMessage("Carry on with the lamp.")).hasValueSatisfying(line -> assertThat(line)
                .startsWith("The captain's kept exchanges cannot be read, so tell the captain: ")
                .endsWith("edi-personality.examples holds a list of the captain's exchanges, each with said, fit, traits, mood and added."));
    }

    private Optional<String> noteOnTheCaptainsMessage(String message) {
        home.primaryHooks().promptSubmitted(SESSION, PromptId.UNNAMED, message);
        return note.lineFor(SESSION, message);
    }
}
