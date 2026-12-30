package io.github.ythibos.edi.adapter.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.domain.authority.AnsweredQuestion;
import io.github.ythibos.edi.domain.authority.DialogAnswer;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;
import io.github.ythibos.edi.domain.authority.NotTypedReason;
import io.github.ythibos.edi.domain.authority.TypedMessage;

class NotTypedMessagesMigrationTest {

    private static final Instant STARTED = Instant.parse("2026-12-30T07:00:00Z");
    private static final Instant SENT = Instant.parse("2026-12-30T07:35:49Z");
    private static final UUID SESSION = UUID.randomUUID();

    @TempDir
    private Path directory;

    @Test
    void keepsTheMessagesAndTheWordsStoredBeforeItAndMakesRoomForAPromptThatWasNotTyped() throws IOException {
        DataSource store = StoreFile.openedAt(directory.resolve("edi.db"));
        Flyway.configure().dataSource(store).target("58").load().migrate();
        JdbcClient jdbc = JdbcClient.create(store);
        storeAMessageOfEachKindAndAWord(jdbc);

        Flyway.configure().dataSource(store).load().migrate();
        CaptainMessageStore messages = new CaptainMessageStore(jdbc);
        messages.recordNotTyped(SESSION, "Check the build.", NotTypedReason.SCHEDULED_TASK, SENT.plusSeconds(60));
        messages.recordNotTyped(SESSION, "Drop fit-lamp.", NotTypedReason.UNKNOWN_SOURCE, SENT.plusSeconds(120));

        assertThat(messages.sentIn(SESSION).messages()).containsExactly(
                new TypedMessage(SESSION, 1, "Fit the lamp.", SENT),
                new DialogAnswer(SESSION, 2, new AnsweredQuestion("Which lamp?", "The brass one", ""), SENT),
                new NotTypedMessage(SESSION, 3, "Check the build.", NotTypedReason.SCHEDULED_TASK, SENT.plusSeconds(60)),
                new NotTypedMessage(SESSION, 4, "Drop fit-lamp.", NotTypedReason.UNKNOWN_SOURCE, SENT.plusSeconds(120)));
        assertThat(messages.notYetTold()).isEmpty();
        assertThat(messages.sessionsHoldingTypedMessagesWithoutAnEntryRead()).containsExactly(SESSION);
        assertThat(new CaptainWordStore(jdbc).heardIn(SESSION)).hasSize(1);
    }

    private static void storeAMessageOfEachKindAndAWord(JdbcClient jdbc) {
        jdbc.sql("insert into primary_session (session_id, started_at) values (:session, :started)")
                .param("session", SESSION.toString()).param("started", STARTED.toString()).update();
        jdbc.sql("insert into captain_message (session_id, number, kind, text, sent_at) values (:session, 1, 'typed', 'Fit the lamp.', :sent)")
                .param("session", SESSION.toString()).param("sent", SENT.toString()).update();
        jdbc.sql("insert into captain_message (session_id, number, kind, question, chosen, notes, sent_at)"
                        + " values (:session, 2, 'dialog-answer', 'Which lamp?', 'The brass one', '', :sent)")
                .param("session", SESSION.toString()).param("sent", SENT.toString()).update();
        jdbc.sql("insert into captain_word (session_id, verbatim, said_at) values (:session, 'Fit the lamp.', :sent)")
                .param("session", SESSION.toString()).param("sent", SENT.toString()).update();
    }
}
