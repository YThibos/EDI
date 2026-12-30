package io.github.ythibos.edi.web.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.testing.PromptShapes;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.web.hook.MessageNotePlace;

class PersonalityReminderTest {

    private static final UUID SESSION = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");

    @TempDir
    private Path directory;

    private TestHome home;
    private PersonalityReminder reminder;

    @BeforeEach
    void openAHome() throws IOException {
        home = TestHome.in(directory).writing("config/personal.yaml", "identity:\n  address: Skipper\nedi-personality:\n  humour: 4\n");
        reminder = new PersonalityReminder(home.personalityQuery());
    }

    @Test
    void speaksAfterTheSparkAndTheMoodAndBeforeTheExample() {
        assertThat(reminder.place()).isGreaterThan(MessageNotePlace.MOOD).isLessThan(MessageNotePlace.EXAMPLE);
    }

    @Test
    void namesTheRepairInsteadOfFailingWhenThePersonalConfigurationIsUnreadable() throws IOException {
        home.writing("config/personal.yaml", "edi-personality:\n  humour: 6\n");

        assertThat(reminder.lineFor(SESSION, "Carry on with the lamp.")).hasValueSatisfying(line -> assertThat(line)
                .startsWith("Your voice cannot be read")
                .endsWith("write a level from 1 to 5 there, or remove the levels from the edi-personality section, keeping its examples, to start from Balanced."));
    }

    @Test
    void remindsOfTheLevelsOnEveryMessageTheCaptainTypes() {
        assertThat(reminder.lineFor(SESSION, "Carry on with the lamp.")).hasValueSatisfying(line -> assertThat(line)
                .startsWith("Your voice in this reply: humour - wit throughout, with callbacks")
                .contains("Address word \"Skipper\": "));
        assertThat(reminder.lineFor(SESSION, "That lamp is a marvel ;)")).isPresent();
    }

    @Test
    void followsTheLevelsTheCaptainSetsBetweenTwoMessages() throws IOException {
        String before = reminder.lineFor(SESSION, "First.").orElseThrow();

        home.writing("config/personal.yaml", "identity:\n  address: Skipper\nedi-personality:\n  humour: 1\n");
        String after = reminder.lineFor(SESSION, "Second.").orElseThrow();

        assertThat(before).contains("humour - wit throughout");
        assertThat(after).contains("humour - no jokes of my own");
    }

    @Test
    void staysSilentOnANoticeOfABackgroundJobAndOnAnOperationalNote() {
        assertThat(reminder.lineFor(SESSION, "<task-notification>The lamp is fitted.</task-notification>")).isEmpty();
        assertThat(reminder.lineFor(SESSION, OperationalText.marked("A worker asks for you."))).isEmpty();
        assertThat(reminder.lineFor(SESSION, "")).isEmpty();
    }

    @Test
    void staysSilentOnASubagentsReportAnotherSessionsMessageAndAContinuationAfterAUsageLimit() {
        assertThat(reminder.lineFor(SESSION, PromptShapes.SUBAGENT_REPORT)).isEmpty();
        assertThat(reminder.lineFor(SESSION, PromptShapes.ANOTHER_SESSIONS_MESSAGE)).isEmpty();
        assertThat(reminder.lineFor(SESSION, PromptShapes.USAGE_LIMIT_CONTINUATION)).isEmpty();
    }

    @Test
    void remindsOnASkillOrSlashCommandTheCaptainTypes() {
        assertThat(reminder.lineFor(SESSION, PromptShapes.TYPED_SLASH_COMMAND)).isPresent();
        assertThat(reminder.lineFor(SESSION, PromptShapes.TYPED_SKILL)).isPresent();
    }
}
