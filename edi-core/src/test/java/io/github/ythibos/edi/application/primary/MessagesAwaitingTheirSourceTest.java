package io.github.ythibos.edi.application.primary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.authority.MessageAwaitingItsSource;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;
import io.github.ythibos.edi.domain.authority.NotTypedReason;
import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.presence.PresenceCause;
import io.github.ythibos.edi.domain.presence.PresenceMode;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.primary.TurnEnd;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

class MessagesAwaitingTheirSourceTest {

    private static final String TRANSCRIPT = "/claude/session.jsonl";
    private static final String WORDS = "Drop the lamp choice.";
    private static final UUID HOLDER = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");
    private static final UUID STANDBY = UUID.fromString("1c9a4e72-5d08-4f3b-b6a1-8e2d7c0f4a15");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void twoPrimarySessionsWhoseHooksRunBeforeClaudeCodeWritesTheEntriesOfTheirPrompts() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queued("choose-lamp", TaskKind.CAPTAIN, "harness", null)));
        home.primaryHooks().sessionStarted(HOLDER, null, SessionSource.LAUNCH);
        home.primaryHooks().sessionStarted(STANDBY, null, SessionSource.LAUNCH);
        home.runtime().sessionHasTranscript(STANDBY, TRANSCRIPT);
        home.changePresence().quiet();
    }

    @Test
    void listsAMessageAsNotTypedAtTheHookThatRunsBeforeItsEntryIsWrittenAndMovesNoPresenceYet() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);

        assertThat(home.captainMessages().sentIn(STANDBY).messages()).singleElement()
                .isEqualTo(new NotTypedMessage(STANDBY, 1, WORDS, NotTypedReason.UNKNOWN_SOURCE, TestHome.START));
        assertThat(home.presenceQuery().current().isPresent()).isFalse();
        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(HOLDER));
    }

    @Test
    void listsTheMessageAsTypedOnceItsEntryIsWrittenAndMovesThePresenceAndClaimsTheRoleItWasSentAt() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).containsExactly(new TypedMessage(STANDBY, 1, WORDS, TestHome.START));

        assertThat(home.captainMessages().sentIn(STANDBY).lastTyped()).hasValueSatisfying(message -> assertThat(message.text()).isEqualTo(WORDS));
        assertThat(home.captainMessages().sentIn(STANDBY).cite(new Citation.Verbatim(WORDS)).source().number()).isEqualTo(1);
        assertThat(home.presenceQuery().current().isPresent()).isTrue();
        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(STANDBY));
    }

    @Test
    void countsTheTurnTheMessageStartedAsOneTheCaptainTypedOnceItsEntryIsWritten() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        assertThat(home.primarySessionStore().get(STANDBY)).hasValueSatisfying(session -> assertThat(session.isInATurnTheCaptainTyped()).isFalse());
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT);

        assertThat(home.primarySessionStore().get(STANDBY)).hasValueSatisfying(session -> assertThat(session.isInATurnTheCaptainTyped()).isTrue());
    }

    @Test
    void settlesAMessageAtTheFirstReadOfTheMessagesThatFindsItsEntry() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        assertThat(home.captainsWord().messages(new CallingSession(STANDBY)).messages()).singleElement().isInstanceOf(NotTypedMessage.class);

        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.captainsWord().messages(new CallingSession(STANDBY)).messages()).singleElement().isInstanceOf(TypedMessage.class);
    }

    @Test
    void refusesTheWordOnAMessageWhoseEntryIsNotWrittenYetAndRecordsItOnceItIs() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);

        assertThatThrownBy(() -> home.captainsWord().record(new CallingSession(STANDBY), new Citation.WholeMessage(1), TaskReference.parse("choose-lamp"), null,
                null, Actor.PRIMARY)).isInstanceOf(Refusal.class).hasMessageContaining("arrived from a source the core could not tell");

        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.captainsWord().record(new CallingSession(STANDBY), new Citation.WholeMessage(1), TaskReference.parse("choose-lamp"), null, null,
                Actor.PRIMARY).verbatim()).isEqualTo(WORDS);
    }

    @Test
    void keepsAMessageATimerSubmittedAsScheduledAndMovesNoPresence() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.SCHEDULED_TASK);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).isEmpty();

        assertThat(home.captainMessages().sentIn(STANDBY).messages()).singleElement()
                .isEqualTo(new NotTypedMessage(STANDBY, 1, WORDS, NotTypedReason.SCHEDULED_TASK, TestHome.START));
        assertThat(home.presenceQuery().current().isPresent()).isFalse();
        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(HOLDER));
    }

    @Test
    void keepsAMessageWhoseEntryNamesNoOriginAsNotTyped() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.NOT_RECORDED);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).isEmpty();

        assertThat(home.captainMessages().sentIn(STANDBY).messages()).singleElement()
                .isEqualTo(new NotTypedMessage(STANDBY, 1, WORDS, NotTypedReason.UNKNOWN_SOURCE, TestHome.START));
        assertThat(home.captainMessages().holdsMessagesAwaitingTheirSource(STANDBY)).isFalse();
    }

    @Test
    void keepsAskingForAnEntryThatIsNotWrittenAtTheNextPromptAndSettlesItWhenItIs() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).isEmpty();

        submittedBeforeItsEntryIsWritten(STANDBY, "Anything else?");

        assertThat(home.captainMessages().awaitingTheirSource(STANDBY)).hasSize(2);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);
        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).containsExactly(new TypedMessage(STANDBY, 1, WORDS, TestHome.START));
        assertThat(home.captainMessages().sentIn(STANDBY).messages().get(0)).isInstanceOf(TypedMessage.class);
    }

    @Test
    void givesTheNotesOfAMessageThatSettlesAtTheNextPromptAtThatPromptAndOnce() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        submittedBeforeItsEntryIsWritten(STANDBY, "Anything else?");

        assertThat(home.primaryHooks().notesClaimedIn(STANDBY)).containsExactly(new TypedMessage(STANDBY, 1, WORDS, TestHome.START));
        assertThat(home.primaryHooks().notesClaimedIn(STANDBY)).isEmpty();
    }

    @Test
    void keepsTheNotesOfAMessageThatASettlingReadFoundOwedUntilAHookGivesThemOnce() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);
        home.captainsWord().messages(new CallingSession(STANDBY));

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).containsExactly(new TypedMessage(STANDBY, 1, WORDS, TestHome.START));
        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).isEmpty();
    }

    @Test
    void settlesAMessageOnceWhateverTheOrderOfTwoCallersThatBothFoundItAwaiting() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        NotTypedMessage awaiting = home.captainMessages().awaitingTheirSource(STANDBY).getFirst().message();

        assertThat(home.captainMessages().settledAsTyped(awaiting)).isTrue();
        assertThat(home.captainMessages().settledAsTyped(awaiting)).isFalse();
        home.captainMessages().settledAsUnplaced(awaiting);

        assertThat(home.captainMessages().sentIn(STANDBY).messages()).singleElement().isEqualTo(new TypedMessage(STANDBY, 1, WORDS, TestHome.START));
    }

    @Test
    void keepsAQuietThatAMeetingSetAfterTheMessageWhenTheMessageSettlesAsTyped() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.presenceStore().save(new Presence(PresenceMode.QUIET, TestHome.START.plusSeconds(30), PresenceCause.MEETING, null, null));
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).hasSize(1);

        assertThat(home.presenceQuery().current().isPresent()).isFalse();
    }

    @Test
    void movesAQuietThatSilenceSetAfterTheMessageToPresentWhenTheMessageSettlesAsTyped() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.presenceStore().save(new Presence(PresenceMode.QUIET, TestHome.START.plusSeconds(30), PresenceCause.SILENCE, null, null));
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).hasSize(1);

        assertThat(home.presenceQuery().current().isPresent()).isTrue();
    }

    @Test
    void keepsAMessageAwaitingItsSourceWhenTheTranscriptCannotBeReadAtTheNextPromptAndSettlesItOnceItCan() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.runtime().transcriptCannotBeRead(true);

        submittedBeforeItsEntryIsWritten(STANDBY, "Anything else?");

        assertThat(home.captainMessages().holdsMessagesAwaitingTheirSource(STANDBY)).isTrue();
        home.runtime().transcriptCannotBeRead(false);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).containsExactly(new TypedMessage(STANDBY, 1, WORDS, TestHome.START));
    }

    @Test
    void leavesTheRoleWithTheSessionTheCaptainTypedInAfterTheMessageThatSettlesLate() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.clock().advance(Duration.ofSeconds(5));
        home.primaryHooks().promptSubmitted(HOLDER, PromptId.UNNAMED, "Anything else?", TRANSCRIPT);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).hasSize(1);

        assertThat(home.primarySessions().holder()).hasValueSatisfying(holder -> assertThat(holder.id()).isEqualTo(HOLDER));
    }

    @Test
    void keepsThePresenceTheCaptainChoseAfterTypingTheMessageThatSettlesLate() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.clock().advance(Duration.ofSeconds(5));
        home.changePresence().quiet();
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT)).hasSize(1);

        assertThat(home.presenceQuery().current().isPresent()).isFalse();
    }

    @Test
    void startsTheTurnOfAMessageThatJoinedARunningTurnAfreshWhenItSettlesAsTyped() {
        home.primaryHooks().promptSubmitted(STANDBY, new PromptId("p1"), "Check the build.", TRANSCRIPT);
        home.primarySessionStore().get(STANDBY).ifPresent(session -> home.primarySessionStore().save(session.stopHeld(TurnEnd.LAYS_OUT_THE_REPLY, new Reply("The old answer."))));
        home.clock().advance(Duration.ofSeconds(5));
        home.runtime().transcriptRecordsTheNextPromptAs(RecordedSource.NOT_YET_WRITTEN);
        home.primaryHooks().promptSubmitted(STANDBY, new PromptId("p1"), WORDS, TRANSCRIPT);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT);

        assertThat(home.primarySessionStore().get(STANDBY)).hasValueSatisfying(session -> {
            assertThat(session.isInATurnTheCaptainTyped()).isTrue();
            assertThat(session.turn().stopsBlocked()).isZero();
            assertThat(session.turn().answer()).isNull();
        });
    }

    @Test
    void leavesALaterTurnAloneWhenAMessageThatStartedAnEarlierOneSettlesAsTyped() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.clock().advance(Duration.ofSeconds(5));
        home.runtime().transcriptRecordsTheNextPromptAs(RecordedSource.SCHEDULED_TASK);
        home.primaryHooks().promptSubmitted(STANDBY, new PromptId("p2"), "Check the build.", TRANSCRIPT);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        home.primaryHooks().messagesSettled(STANDBY, TRANSCRIPT);

        assertThat(home.primarySessionStore().get(STANDBY)).hasValueSatisfying(session -> assertThat(session.isInATurnTheCaptainTyped()).isFalse());
    }

    @Test
    void remembersThePromptIdTheHookCarriedForAMessageAwaitingItsSource() {
        home.runtime().transcriptRecordsTheNextPromptAs(RecordedSource.NOT_YET_WRITTEN);
        home.primaryHooks().promptSubmitted(STANDBY, new PromptId("p1"), WORDS, TRANSCRIPT);

        assertThat(home.captainMessages().awaitingTheirSource(STANDBY)).extracting(MessageAwaitingItsSource::prompt).containsExactly(new PromptId("p1"));
    }

    @Test
    void settlesTheMessagesOfAnEarlierPromptBeforeItRecordsTheNextOne() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        submittedBeforeItsEntryIsWritten(STANDBY, "Anything else?");

        assertThat(home.captainMessages().sentIn(STANDBY).messages()).satisfiesExactly(
                first -> assertThat(first).isEqualTo(new TypedMessage(STANDBY, 1, WORDS, TestHome.START)),
                second -> assertThat(second).isInstanceOf(NotTypedMessage.class));
    }

    @Test
    void settlesNothingWhenTheHookNamesNoTranscript() {
        submittedBeforeItsEntryIsWritten(STANDBY, WORDS);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.primaryHooks().messagesSettled(STANDBY, null)).isEmpty();

        assertThat(home.captainMessages().holdsMessagesAwaitingTheirSource(STANDBY)).isTrue();
    }

    @Test
    void goesOnWhenTheTranscriptOfTheSessionCannotBeFoundOnTheDefaultLogin() {
        submittedBeforeItsEntryIsWritten(HOLDER, WORDS);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);

        assertThat(home.captainsWord().messages(new CallingSession(HOLDER)).messages()).singleElement().isInstanceOf(NotTypedMessage.class);
    }

    private void submittedBeforeItsEntryIsWritten(UUID session, String words) {
        home.runtime().transcriptRecordsTheNextPromptAs(RecordedSource.NOT_YET_WRITTEN);
        home.primaryHooks().promptSubmitted(session, PromptId.UNNAMED, words, TRANSCRIPT);
    }
}
