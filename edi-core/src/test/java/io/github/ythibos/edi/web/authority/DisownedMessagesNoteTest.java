package io.github.ythibos.edi.web.authority;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.web.hook.MessageNotePlace;

class DisownedMessagesNoteTest {

    private static final String TRANSCRIPT = "/claude/session.jsonl";

    @TempDir
    private Path directory;

    private TestHome home;
    private UUID session;
    private DisownedMessagesNote note;

    @BeforeEach
    void aSessionThatRecordedATimerAsTheCaptainsMessage() throws IOException {
        home = TestHome.in(directory);
        session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "Check the build.", null);
        home.jdbc().sql("update captain_message set checked_against_transcript = 0").update();
        home.runtime().transcriptHoldsScheduledPrompt("Check the build.");
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "Is the lamp lit?", TRANSCRIPT);
        note = new DisownedMessagesNote(home.disownedMessages());
    }

    @Test
    void speaksFirstOfTheNotes() {
        assertThat(note.place()).isLessThan(MessageNotePlace.SPARK);
    }

    @Test
    void tellsTheCaptainOnceWhichMessageWasTakenBackAndWhy() {
        assertThat(note.lineFor(session, "Is the lamp lit?")).hasValue("Tell the captain once: message 1 (\"Check the build.\") arrived from a scheduled task."
                + " Each was recorded as one of the captain's messages before, any word given on it is void, and it authorises nothing.");
        assertThat(note.lineFor(session, "Is the lamp lit?")).isEmpty();
    }
}
