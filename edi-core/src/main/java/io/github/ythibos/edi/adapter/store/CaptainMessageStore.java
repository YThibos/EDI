package io.github.ythibos.edi.adapter.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.authority.AnsweredQuestion;
import io.github.ythibos.edi.domain.authority.CaptainMessage;
import io.github.ythibos.edi.domain.authority.CaptainMessages;
import io.github.ythibos.edi.domain.authority.DialogAnswer;
import io.github.ythibos.edi.domain.authority.MessageAwaitingItsSource;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;
import io.github.ythibos.edi.domain.authority.NotTypedReason;
import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.primary.PromptId;

@Component
public class CaptainMessageStore {

    private static final String TYPED = "typed";
    private static final String DIALOG_ANSWER = "dialog-answer";
    private static final String SCHEDULED = NotTypedReason.SCHEDULED_TASK.stored();
    private static final String UNPLACED = NotTypedReason.UNKNOWN_SOURCE.stored();
    private static final int CHECKED = 1;
    private static final int NOT_CHECKED = 0;
    private static final int NOTES_OWED = 1;
    private static final int NOTHING_OWED = 0;

    private final JdbcClient store;

    public CaptainMessageStore(JdbcClient store) {
        this.store = store;
    }

    public TypedMessage recordTyped(UUID session, String text, Instant sentAt) {
        TypedMessage message = new TypedMessage(session, nextNumberIn(session), text, sentAt);
        store.sql("insert into captain_message (session_id, number, kind, text, sent_at, checked_against_transcript) values (:session, :number, :kind, :text, :sent, 1)")
                .param("session", session.toString())
                .param("number", message.number())
                .param("kind", TYPED)
                .param("text", message.text())
                .param("sent", Columns.text(sentAt))
                .update();
        return message;
    }

    public NotTypedMessage recordNotTyped(UUID session, String text, NotTypedReason reason, Instant receivedAt) {
        return recordNotTyped(session, text, reason, receivedAt, CHECKED, null);
    }

    public NotTypedMessage recordAwaitingItsSource(UUID session, String text, Instant receivedAt, PromptId prompt) {
        return recordNotTyped(session, text, NotTypedReason.UNKNOWN_SOURCE, receivedAt, NOT_CHECKED, prompt);
    }

    public List<MessageAwaitingItsSource> awaitingTheirSource(UUID session) {
        return store.sql("select session_id, number, kind, text, question, chosen, notes, sent_at, prompt_id from captain_message"
                        + " where session_id = :session and kind = :kind and checked_against_transcript = 0 order by number")
                .param("session", session.toString())
                .param("kind", UNPLACED)
                .query((row, _) -> new MessageAwaitingItsSource((NotTypedMessage) message(row), new PromptId(row.getString("prompt_id"))))
                .list();
    }

    public boolean holdsMessagesAwaitingTheirSource(UUID session) {
        return store.sql("select count(*) from captain_message where session_id = :session and kind = :kind and checked_against_transcript = 0")
                .param("session", session.toString())
                .param("kind", UNPLACED)
                .query(Integer.class)
                .single() > 0;
    }

    public boolean settledAsTyped(NotTypedMessage awaiting) {
        return settled(awaiting, TYPED, NOTES_OWED);
    }

    public void settledAsScheduled(NotTypedMessage awaiting) {
        settled(awaiting, SCHEDULED, NOTHING_OWED);
    }

    public void settledAsUnplaced(NotTypedMessage awaiting) {
        settled(awaiting, UNPLACED, NOTHING_OWED);
    }

    public List<TypedMessage> notesClaimedIn(UUID session) {
        return store.sql("select session_id, number, kind, text, question, chosen, notes, sent_at from captain_message"
                        + " where session_id = :session and kind = :kind and notes_owed = 1 order by number")
                .param("session", session.toString())
                .param("kind", TYPED)
                .query((row, _) -> (TypedMessage) message(row))
                .list().stream()
                .filter(this::notesGiven)
                .toList();
    }

    public List<NotTypedMessage> disownedAsScheduled(UUID session, List<String> scheduledTexts) {
        List<NotTypedMessage> disowned = typedNotYetCheckedIn(session).stream().filter(message -> scheduledTexts.contains(message.wholeText()))
                .map(this::asScheduled).toList();
        disowned.forEach(message -> store.sql("update captain_message set kind = :kind, told_at = null where session_id = :session and number = :number")
                .param("kind", SCHEDULED)
                .param("session", session.toString())
                .param("number", message.number())
                .update());
        checked(session);
        return disowned;
    }

    public boolean holdsTypedMessagesNotYetChecked(UUID session) {
        return store.sql("select count(*) from captain_message where session_id = :session and kind = 'typed' and checked_against_transcript = 0")
                .param("session", session.toString())
                .query(Integer.class)
                .single() > 0;
    }

    public List<UUID> sessionsHoldingTypedMessagesNotYetChecked() {
        return store.sql("select distinct session_id from captain_message where kind = 'typed' and checked_against_transcript = 0 order by session_id")
                .query((row, _) -> UUID.fromString(row.getString(1)))
                .list();
    }

    public List<NotTypedMessage> notYetTold() {
        return store.sql("select session_id, number, kind, text, question, chosen, notes, sent_at from captain_message"
                        + " where kind in ('scheduled', 'unplaced') and told_at is null order by sent_at, session_id, number")
                .query((row, _) -> (NotTypedMessage) message(row))
                .list();
    }

    public void told(List<NotTypedMessage> messages, Instant at) {
        messages.forEach(message -> store.sql("update captain_message set told_at = :at where session_id = :session and number = :number")
                .param("at", Columns.text(at))
                .param("session", message.session().toString())
                .param("number", message.number())
                .update());
    }

    public DialogAnswer recordDialogAnswer(UUID session, AnsweredQuestion answer, Instant sentAt) {
        DialogAnswer message = new DialogAnswer(session, nextNumberIn(session), answer, sentAt);
        store.sql("insert into captain_message (session_id, number, kind, question, chosen, notes, sent_at)"
                        + " values (:session, :number, :kind, :question, :chosen, :notes, :sent)")
                .param("session", session.toString())
                .param("number", message.number())
                .param("kind", DIALOG_ANSWER)
                .param("question", answer.question())
                .param("chosen", answer.chosen())
                .param("notes", answer.notes())
                .param("sent", Columns.text(sentAt))
                .update();
        return message;
    }

    public CaptainMessages sentIn(UUID session) {
        return new CaptainMessages(store.sql("select session_id, number, kind, text, question, chosen, notes, sent_at from captain_message where session_id = :session order by number")
                .param("session", session.toString())
                .query((row, _) -> message(row))
                .list());
    }

    public List<DialogAnswer> dialogAnswersOfEverySession() {
        return store.sql("select session_id, number, kind, text, question, chosen, notes, sent_at from captain_message where kind = :kind order by sent_at, session_id, number")
                .param("kind", DIALOG_ANSWER)
                .query((row, _) -> (DialogAnswer) message(row))
                .list();
    }

    public int typedCountIn(UUID session) {
        return store.sql("select count(*) from captain_message where session_id = :session and kind = :kind")
                .param("session", session.toString())
                .param("kind", TYPED)
                .query((row, _) -> row.getInt(1))
                .single();
    }

    private NotTypedMessage recordNotTyped(UUID session, String text, NotTypedReason reason, Instant receivedAt, int checkedAgainstTheTranscript,
            PromptId prompt) {
        NotTypedMessage message = new NotTypedMessage(session, nextNumberIn(session), text, reason, receivedAt);
        store.sql("insert into captain_message (session_id, number, kind, text, sent_at, told_at, checked_against_transcript, prompt_id)"
                        + " values (:session, :number, :kind, :text, :sent, :sent, :checked, :prompt)")
                .param("session", session.toString())
                .param("number", message.number())
                .param("kind", reason.stored())
                .param("text", message.text())
                .param("sent", Columns.text(receivedAt))
                .param("checked", checkedAgainstTheTranscript)
                .param("prompt", prompt != null && prompt.isNamed() ? prompt.value() : null)
                .update();
        return message;
    }

    private boolean settled(NotTypedMessage awaiting, String kind, int notesOwed) {
        return store.sql("update captain_message set kind = :kind, checked_against_transcript = 1, notes_owed = :owed"
                        + " where session_id = :session and number = :number and kind = :awaiting and checked_against_transcript = 0")
                .param("kind", kind)
                .param("owed", notesOwed)
                .param("session", awaiting.session().toString())
                .param("number", awaiting.number())
                .param("awaiting", UNPLACED)
                .update() == 1;
    }

    private boolean notesGiven(TypedMessage message) {
        return store.sql("update captain_message set notes_owed = 0 where session_id = :session and number = :number and notes_owed = 1")
                .param("session", message.session().toString())
                .param("number", message.number())
                .update() == 1;
    }

    private void checked(UUID session) {
        store.sql("update captain_message set checked_against_transcript = 1 where session_id = :session and kind = 'typed'")
                .param("session", session.toString())
                .update();
    }

    private List<TypedMessage> typedNotYetCheckedIn(UUID session) {
        return store.sql("select session_id, number, kind, text, question, chosen, notes, sent_at from captain_message"
                        + " where session_id = :session and kind = 'typed' and checked_against_transcript = 0 order by number")
                .param("session", session.toString())
                .query((row, _) -> (TypedMessage) message(row))
                .list();
    }

    private NotTypedMessage asScheduled(TypedMessage typed) {
        return new NotTypedMessage(typed.session(), typed.number(), typed.text(), NotTypedReason.SCHEDULED_TASK, typed.sentAt());
    }

    private int nextNumberIn(UUID session) {
        return store.sql("select coalesce(max(number), 0) + 1 from captain_message where session_id = :session")
                .param("session", session.toString())
                .query((row, _) -> row.getInt(1))
                .single();
    }

    private static CaptainMessage message(ResultSet row) throws SQLException {
        UUID session = UUID.fromString(row.getString("session_id"));
        int number = row.getInt("number");
        Instant sentAt = Columns.instant(row.getString("sent_at"));
        String kind = row.getString("kind");
        if (TYPED.equals(kind)) {
            return new TypedMessage(session, number, row.getString("text"), sentAt);
        }
        if (DIALOG_ANSWER.equals(kind)) {
            return new DialogAnswer(session, number, new AnsweredQuestion(row.getString("question"), row.getString("chosen"), row.getString("notes")), sentAt);
        }
        return new NotTypedMessage(session, number, row.getString("text"), NotTypedReason.stored(kind), sentAt);
    }
}
