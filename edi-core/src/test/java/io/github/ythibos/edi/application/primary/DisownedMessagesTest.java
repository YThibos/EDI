package io.github.ythibos.edi.application.primary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.authority.NotTypedMessage;
import io.github.ythibos.edi.domain.authority.NotTypedReason;
import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

class DisownedMessagesTest {

    private static final String TRANSCRIPT = "/claude/session.jsonl";
    private static final String TIMERS_WORDS = "Drop the lamp choice.";
    private static final String CAPTAINS_WORDS = "Drop the horn choice.";

    @TempDir
    private Path directory;

    private final List<Runnable> loggers = new ArrayList<>();
    private TestHome home;
    private UUID session;

    @BeforeEach
    void aSessionWhoseTimerWasRecordedAsTheCaptainsAndWhoseWordsWereGivenOnIt() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    base: main\n");
        home.storing(List.of(WorkerFixtures.queued("choose-lamp", TaskKind.CAPTAIN, "harness", null), WorkerFixtures.queued("choose-horn", TaskKind.CAPTAIN, "harness", null)));
        session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        typedBeforeTheTranscriptIsKnown(TIMERS_WORDS);
        typedBeforeTheTranscriptIsKnown(CAPTAINS_WORDS);
        said(TIMERS_WORDS, "choose-lamp");
        said(CAPTAINS_WORDS, "choose-horn");
        home.runtime().transcriptHoldsScheduledPrompt(TIMERS_WORDS);
        home.jdbc().sql("update captain_message set checked_against_transcript = 0").update();
    }

    @AfterEach
    void detachTheLogAppenders() {
        loggers.forEach(Runnable::run);
    }

    @Test
    void reclassifiesAMessageRecordedAsTypedThatATimerSubmittedAndKeepsTheCaptainsOwn() {
        typed("Is the lamp lit?");

        assertThat(home.captainMessages().sentIn(session).messages()).satisfiesExactly(
                first -> assertThat(first).isEqualTo(new NotTypedMessage(session, 1, TIMERS_WORDS, NotTypedReason.SCHEDULED_TASK, TestHome.START)),
                second -> assertThat(second).isInstanceOf(TypedMessage.class),
                third -> assertThat(third).isInstanceOf(TypedMessage.class));
    }

    @Test
    void voidsTheWordGivenOnATimersMessageAndKeepsTheWordGivenOnTheCaptainsOwn() {
        typed("Is the lamp lit?");

        assertThatThrownBy(() -> home.dropTask().drop(TaskReference.parse("choose-lamp"), false, new CallingSession(session), Actor.PRIMARY))
                .isInstanceOf(Refusal.class).hasMessageContaining("you need the captain's word on choose-lamp");
        assertThat(home.dropTask().drop(TaskReference.parse("choose-horn"), false, new CallingSession(session), Actor.PRIMARY).task().state())
                .isEqualTo(TaskState.DROPPED);
    }

    @Test
    void tellsTheCaptainOnceWhichMessagesWereTakenBackAndNeverAgain() {
        typed("Is the lamp lit?");

        assertThat(home.disownedMessages().toTell()).singleElement().satisfies(message -> {
            assertThat(message.number()).isEqualTo(1);
            assertThat(message.reason()).isEqualTo(NotTypedReason.SCHEDULED_TASK);
        });
        assertThat(home.disownedMessages().toTell()).isEmpty();
    }

    @Test
    void readsTheTranscriptOfASessionOnceWhileTheCoreRuns() {
        typed("Is the lamp lit?");
        home.runtime().transcriptHoldsScheduledPrompt(CAPTAINS_WORDS);

        typed("Anything else?");

        assertThat(home.captainMessages().sentIn(session).lastTyped()).hasValueSatisfying(message -> assertThat(message.text()).isEqualTo("Anything else?"));
        assertThat(home.captainMessages().sentIn(session).cite(new Citation.Verbatim(CAPTAINS_WORDS)).source().number()).isEqualTo(2);
    }

    @Test
    void tellsNothingOfASessionWhoseMessagesNoTimerSubmitted() {
        UUID other = UUID.randomUUID();
        home.primaryHooks().sessionStarted(other, null, SessionSource.LAUNCH);

        home.primaryHooks().promptSubmitted(other, PromptId.UNNAMED, "Is the lamp lit?", TRANSCRIPT);

        assertThat(home.disownedMessages().toTell()).isEmpty();
        assertThat(home.captainMessages().sentIn(other).lastTyped()).isPresent();
    }

    @Test
    void takesBackNothingAndTriesAgainOnTheNextPromptWhenTheTranscriptCannotBeRead() {
        home.runtime().transcriptCannotBeRead(true);
        typed("Is the lamp lit?");
        assertThat(home.captainMessages().sentIn(session).messages().get(0)).isInstanceOf(TypedMessage.class);

        home.runtime().transcriptCannotBeRead(false);
        typed("Anything else?");

        assertThat(home.captainMessages().sentIn(session).messages().get(0)).isInstanceOf(NotTypedMessage.class);
    }

    @Test
    void neverTakesBackAMessageWhoseOwnTranscriptEntryProvedItTypedEvenWhenATimerHadTheSameWords() {
        typed("Is the lamp lit?");
        typed(TIMERS_WORDS);
        home.runtime().sessionHasTranscript(session, TRANSCRIPT);

        afterACoreRestart().timerMessagesRecordedAsTypedInEverySession();

        assertThat(home.captainMessages().sentIn(session).messages().get(3)).isInstanceOf(TypedMessage.class);
    }

    @Test
    void keepsTheWordGivenOnALaterMessageWhoseOwnEntryProvedItTypedWhenAnEarlierOneWithTheSameWordsIsTakenBack() {
        typedBeforeTheTranscriptIsKnown(TIMERS_WORDS);
        home.jdbc().sql("update captain_message set checked_against_transcript = 1 where number = 3").update();
        said(TIMERS_WORDS, "choose-lamp");

        typed("Is the lamp lit?");

        assertThat(home.captainMessages().sentIn(session).messages().get(2)).isInstanceOf(TypedMessage.class);
        assertThat(home.captainWords().heardIn(session)).extracting(word -> word.task()).hasSize(2);
    }

    @Test
    void voidsAWordRecordedBeforeWordsKnewTheirMessageByItsTextAlone() {
        home.jdbc().sql("update captain_word set message_number = null").update();

        typed("Is the lamp lit?");

        assertThatThrownBy(() -> home.dropTask().drop(TaskReference.parse("choose-lamp"), false, new CallingSession(session), Actor.PRIMARY))
                .isInstanceOf(Refusal.class);
    }

    @Test
    void readsTheTranscriptOfASessionAtMostOnceWhateverTheNumberOfCoreStarts() {
        home.runtime().sessionHasTranscript(session, TRANSCRIPT);
        home.disownedMessages().timerMessagesRecordedAsTypedInEverySession();
        home.runtime().transcriptHoldsScheduledPrompt(CAPTAINS_WORDS);

        afterACoreRestart().timerMessagesRecordedAsTypedInEverySession();

        assertThat(home.captainMessages().sentIn(session).messages().get(1)).isInstanceOf(TypedMessage.class);
    }

    @Test
    void goesOnToTheNextSessionWhenTheLookupOfATranscriptFails() {
        UUID other = UUID.randomUUID();
        home.primaryHooks().sessionStarted(other, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(other, PromptId.UNNAMED, TIMERS_WORDS, null);
        home.jdbc().sql("update captain_message set checked_against_transcript = 0").update();
        home.runtime().sessionHasTranscript(session, TRANSCRIPT);
        home.runtime().sessionHasTranscript(other, TRANSCRIPT);
        UUID failing = session.toString().compareTo(other.toString()) < 0 ? session : other;
        UUID checked = failing.equals(session) ? other : session;
        home.runtime().transcriptLookupFailsFor(failing);

        home.disownedMessages().timerMessagesRecordedAsTypedInEverySession();

        assertThat(home.captainMessages().sentIn(failing).messages().get(0)).isInstanceOf(TypedMessage.class);
        assertThat(home.captainMessages().sentIn(checked).messages().get(0)).isInstanceOf(NotTypedMessage.class);
    }

    @Test
    void takesBackAtTheStartOfTheCoreInEverySessionWhoseTranscriptIsFound() {
        home.runtime().sessionHasTranscript(session, TRANSCRIPT);

        home.disownedMessages().timerMessagesRecordedAsTypedInEverySession();

        assertThat(home.captainMessages().sentIn(session).messages().get(0)).isInstanceOf(NotTypedMessage.class);
        assertThatThrownBy(() -> home.dropTask().drop(TaskReference.parse("choose-lamp"), false, new CallingSession(session), Actor.PRIMARY))
                .isInstanceOf(Refusal.class);
    }

    @Test
    void tellsTheCaptainInAnotherSessionAboutTheMessagesTakenBackInAnEndedOne() {
        home.runtime().sessionHasTranscript(session, TRANSCRIPT);
        home.disownedMessages().timerMessagesRecordedAsTypedInEverySession();

        assertThat(home.disownedMessages().toTell()).singleElement().satisfies(message -> assertThat(message.session()).isEqualTo(session));
    }

    @Test
    void saysWhichSessionWasLeftUncheckedAndNeverAsksAgainWhenItsTranscriptWasNotFound() {
        ListAppender<ILoggingEvent> logged = loggedByTheCheck();

        home.disownedMessages().timerMessagesRecordedAsTypedInEverySession();
        home.disownedMessages().timerMessagesRecordedAsTypedInEverySession();

        assertThat(logged.list).singleElement().satisfies(event -> assertThat(event.getFormattedMessage())
                .isEqualTo("The messages of session " + session + " were not checked against its transcript, which was not found."));
        assertThat(home.captainMessages().sessionsHoldingTypedMessagesNotYetChecked()).isEmpty();
    }

    @Test
    void saysWhichSessionWasLeftUncheckedAndAsksAgainWhenItsTranscriptCouldNotBeRead() {
        ListAppender<ILoggingEvent> logged = loggedByTheCheck();
        home.runtime().transcriptCannotBeRead(true);

        typed("Is the lamp lit?");

        assertThat(logged.list).singleElement().satisfies(event -> assertThat(event.getFormattedMessage())
                .isEqualTo("The messages of session " + session + " were not checked against its transcript, which could not be read."));
        assertThat(home.captainMessages().sessionsHoldingTypedMessagesNotYetChecked()).containsExactly(session);
    }

    private ListAppender<ILoggingEvent> loggedByTheCheck() {
        Logger logger = (Logger) LoggerFactory.getLogger(DisownedMessages.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        loggers.add(() -> logger.detachAppender(appender));
        return appender;
    }

    private DisownedMessages afterACoreRestart() {
        return new DisownedMessages(home.captainMessages(), home.captainWords(), home.runtime(), home.clock(), home.transaction());
    }

    private void typed(String words) {
        home.primaryHooks().promptSubmitted(session, PromptId.UNNAMED, words, TRANSCRIPT);
    }

    private void typedBeforeTheTranscriptIsKnown(String words) {
        home.primaryHooks().promptSubmitted(session, PromptId.UNNAMED, words, null);
    }

    private void said(String words, String task) {
        home.captainsWord().record(new CallingSession(session), new Citation.Verbatim(words), TaskReference.parse(task), null, null, Actor.PRIMARY);
    }
}
