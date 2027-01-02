package io.github.ythibos.edi.application.primary;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.presence.PresenceCause;
import io.github.ythibos.edi.domain.presence.PresenceMode;
import io.github.ythibos.edi.domain.primary.PrimarySession;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.TurnEnd;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.testing.TestHome;

class WhatSettlingAMessageMovesTest {

    private static final String TRANSCRIPT = "/claude/session.jsonl";
    private static final String WORDS = "Fit the lamp.";
    private static final PromptId TURN = new PromptId("p1");
    private static final UUID FIRST = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");
    private static final UUID SECOND = UUID.fromString("1c9a4e72-5d08-4f3b-b6a1-8e2d7c0f4a15");
    private static final UUID THIRD = UUID.fromString("5b7d3f10-92ce-4a68-8d41-c06e9a2b7f34");
    private static final Instant TYPED = TestHome.START.plus(Duration.ofMinutes(10));
    private static final Act NOTHING = _ -> {
    };
    private static final Act A_ROUND = home -> home.followThePresence().follow();

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHomeReadingOutlook() throws IOException {
        home = TestHome.in(directory).writing("config/machine.yaml", "presence:\n  calendar: outlook\n");
        home.windowsSide().showingTheCalendar("[]");
        home.primaryHooks().sessionStarted(FIRST, null, SessionSource.LAUNCH);
    }

    static Stream<PresenceRow> presenceRows() {
        return Stream.of(
                new PresenceRow("present, and nothing happened since", NOTHING, null, NOTHING, 1, present(-10)),
                new PresenceRow("present, and a meeting began since that no round has seen", NOTHING, new Meeting(1, 30), NOTHING, 2, quiet(PresenceCause.MEETING, 1)),
                new PresenceRow("quiet the captain chose before", set(PresenceMode.QUIET, PresenceCause.CAPTAIN, -2), null, NOTHING, 1, present(0)),
                new PresenceRow("away the captain chose before", home -> home.changePresence().away("Carry on with the lamp."), null, NOTHING, 1, present(0)),
                new PresenceRow("quiet by silence from before", set(PresenceMode.QUIET, PresenceCause.SILENCE, -2), null, NOTHING, 1, present(0)),
                new PresenceRow("quiet for a meeting that began before and still runs", set(PresenceMode.QUIET, PresenceCause.MEETING, -5), new Meeting(-5, 30), A_ROUND, 1, present(0)),
                new PresenceRow("quiet set after for a meeting that began before", NOTHING, new Meeting(-1, 30), A_ROUND, 1, present(0)),
                new PresenceRow("quiet the captain chose before, and a meeting began since", set(PresenceMode.QUIET, PresenceCause.CAPTAIN, -2), new Meeting(1, 30), A_ROUND, 2, quiet(PresenceCause.MEETING, 1)),
                new PresenceRow("away the captain chose before, and a meeting began since", home -> home.changePresence().away("Carry on with the lamp."), new Meeting(1, 30), A_ROUND, 2, quiet(PresenceCause.MEETING, 1)),
                new PresenceRow("quiet by silence from before, and a meeting began since", set(PresenceMode.QUIET, PresenceCause.SILENCE, -2), new Meeting(1, 30), A_ROUND, 2, quiet(PresenceCause.MEETING, 1)),
                new PresenceRow("quiet by silence from before, and a meeting began and ended since", set(PresenceMode.QUIET, PresenceCause.SILENCE, -2), new Meeting(1, 2), A_ROUND, 4, quiet(PresenceCause.MEETING, 1)),
                new PresenceRow("quiet by silence set after", NOTHING, null, at(5, A_ROUND), 6, present(0)),
                new PresenceRow("quiet by silence set after, and a meeting began since", NOTHING, new Meeting(6, 30), at(5, A_ROUND), 7, quiet(PresenceCause.MEETING, 6)),
                new PresenceRow("silent past the limit since the message", set(PresenceMode.QUIET, PresenceCause.CAPTAIN, -2), null, NOTHING, 16, quiet(PresenceCause.SILENCE, 15)),
                new PresenceRow("quiet for a meeting set after, for a meeting that began after", NOTHING, new Meeting(1, 30), at(1, A_ROUND), 2, quiet(PresenceCause.MEETING, 1)),
                new PresenceRow("quiet the captain chose after", NOTHING, null, at(1, home -> home.changePresence().quiet()), 2, quiet(PresenceCause.CAPTAIN, 1)),
                new PresenceRow("away the captain chose after", NOTHING, null, at(1, home -> home.changePresence().away("Carry on with the lamp.")), 2, new Expected(PresenceMode.AWAY, PresenceCause.CAPTAIN, 1)),
                new PresenceRow("a demo the captain began after, and a meeting began since", set(PresenceMode.QUIET, PresenceCause.CAPTAIN, -2), new Meeting(2, 30), at(1, home -> home.changePresence().demo()), 3, present(1)),
                new PresenceRow("a demo from before that has ended, and a meeting it covered began and ended since", demoUntil(4), new Meeting(1, 3), at(1, A_ROUND), 6, present(-2)),
                new PresenceRow("a demo from before that a round ended, and a meeting it covered began and ended since", demoUntil(4), new Meeting(1, 3), at(5, A_ROUND), 6, present(-2)),
                new PresenceRow("a demo from before that has ended, and a meeting that outlasts it began since", demoUntil(4), new Meeting(1, 30), at(1, A_ROUND), 6, quiet(PresenceCause.MEETING, 1)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("presenceRows")
    void movesThePresenceAsIfTheMessageHadCountedWhenItArrived(PresenceRow row) throws IOException {
        if (row.meeting() != null) {
            home.windowsSide().showingTheCalendar(row.meeting().asTheCalendarShowsIt());
        }
        A_ROUND.on(home);
        home.clock().advance(Duration.between(home.clock().now(), TYPED));
        row.before().on(home);
        typedBeforeItsEntryIsWritten(FIRST, TURN);
        row.since().on(home);
        home.clock().advance(Duration.between(home.clock().now(), minutesAfterTheMessage(row.settledAfter())));
        long calendarReads = home.windowsSide().calendarReads();

        settled(FIRST);

        assertThat(home.presenceQuery().current()).extracting(Presence::mode, Presence::cause, Presence::since)
                .containsExactly(row.expected().mode(), row.expected().cause(), minutesAfterTheMessage(row.expected().since()));
        assertThat(home.windowsSide().calendarReads()).isEqualTo(calendarReads);
    }

    @Test
    void movesThePresenceToPresentWhenThePersonalConfigurationCannotBeRead() throws IOException {
        home.changePresence().quiet();
        home.clock().advance(Duration.ofMinutes(10));
        typedBeforeItsEntryIsWritten(FIRST, TURN);
        home.writing("config/personal.yaml", "presence:\n  autoQuietAfter: soon\n");

        settled(FIRST);

        assertThat(home.captainMessages().sentIn(FIRST).lastTyped()).isPresent();
        assertThat(home.presenceQuery().current()).isEqualTo(Presence.presentSince(TYPED));
    }

    @Test
    void takesTheRoleFromASessionThatOnlyStartedAfterTheMessage() {
        home.primaryHooks().sessionStarted(SECOND, null, SessionSource.LAUNCH);
        home.primaryHooks().sessionEnded(FIRST, null);
        typedBeforeItsEntryIsWritten(SECOND, TURN);
        home.clock().advance(Duration.ofSeconds(5));
        home.primaryHooks().sessionStarted(THIRD, null, SessionSource.LAUNCH);
        assertThat(holder()).isEqualTo(THIRD);

        settled(SECOND);

        assertThat(holder()).isEqualTo(SECOND);
    }

    @Test
    void leavesTheRoleWithTheSessionTypedInAfterTheMessageAndFallsBackToTheMessagesSessionWhenThatOneEnds() {
        home.primaryHooks().sessionStarted(SECOND, null, SessionSource.LAUNCH);
        home.primaryHooks().sessionStarted(THIRD, null, SessionSource.LAUNCH);
        home.clock().advance(Duration.ofSeconds(5));
        typedBeforeItsEntryIsWritten(SECOND, TURN);
        home.clock().advance(Duration.ofSeconds(5));
        home.primaryHooks().promptSubmitted(THIRD, null, PromptId.UNNAMED, "Paint the wall.", TRANSCRIPT);

        settled(SECOND);

        assertThat(holder()).isEqualTo(THIRD);
        home.primaryHooks().sessionEnded(THIRD, null);
        assertThat(holder()).isEqualTo(SECOND);
    }

    @Test
    void keepsTheClaimOfTheHolderTypedInAgainAfterTheMessage() {
        typedBeforeItsEntryIsWritten(FIRST, TURN);
        home.clock().advance(Duration.ofSeconds(5));
        home.primaryHooks().promptSubmitted(FIRST, null, PromptId.UNNAMED, "Paint the wall.", TRANSCRIPT);
        Instant claimed = session(FIRST).claimedAt();

        settled(FIRST);

        assertThat(session(FIRST).claimedAt()).isEqualTo(claimed);
        assertThat(session(FIRST).typedAt()).isEqualTo(home.clock().now());
    }

    @Test
    void keepsTheStopsHeldAndTheAnswerOfTheTurnTheMessageItselfStarted() {
        typedBeforeItsEntryIsWritten(FIRST, TURN);
        home.primarySessionStore().save(session(FIRST).stopHeld(TurnEnd.STARTS_THE_WAIT, new Reply("The lamp burns."), home.clock().now()));

        settled(FIRST);

        assertThat(session(FIRST).isInATurnTheCaptainTyped()).isTrue();
        assertThat(session(FIRST).turn().stopsBlocked()).isOne();
        assertThat(session(FIRST).turn().answer()).isEqualTo(new Reply("The lamp burns."));
    }

    private void typedBeforeItsEntryIsWritten(UUID session, PromptId turn) {
        home.runtime().transcriptRecordsTheNextPromptAs(RecordedSource.NOT_YET_WRITTEN);
        home.primaryHooks().promptSubmitted(session, null, turn, WORDS, TRANSCRIPT);
    }

    private void settled(UUID session) {
        home.runtime().transcriptHoldsTheEntryOfTheMessage(WORDS, RecordedSource.TYPED_BY_A_PERSON);
        assertThat(home.primaryHooks().messagesSettled(session, TRANSCRIPT)).hasSize(1);
    }

    private UUID holder() {
        return home.primarySessions().holder().orElseThrow().id();
    }

    private PrimarySession session(UUID id) {
        return home.primarySessionStore().get(id).orElseThrow();
    }

    private static Act set(PresenceMode mode, PresenceCause cause, int since) {
        return home -> home.presenceStore().save(new Presence(mode, minutesAfterTheMessage(since), cause, null, null));
    }

    private static Act demoUntil(int until) {
        return home -> home.presenceStore()
                .save(new Presence(PresenceMode.PRESENT, minutesAfterTheMessage(-2), PresenceCause.CAPTAIN, null, minutesAfterTheMessage(until)));
    }

    private static Act at(int minutes, Act act) {
        return home -> {
            home.clock().advance(Duration.between(home.clock().now(), minutesAfterTheMessage(minutes)));
            act.on(home);
        };
    }

    private static Expected present(int since) {
        return new Expected(PresenceMode.PRESENT, PresenceCause.CAPTAIN, since);
    }

    private static Expected quiet(PresenceCause cause, int since) {
        return new Expected(PresenceMode.QUIET, cause, since);
    }

    private static Instant minutesAfterTheMessage(int minutes) {
        return TYPED.plus(Duration.ofMinutes(minutes));
    }

    private interface Act {

        void on(TestHome home);
    }

    private record Meeting(int start, int end) {

        String asTheCalendarShowsIt() {
            return "[{\"Subject\":\"Sprint review\",\"Start\":\"" + minutesAfterTheMessage(start) + "\",\"End\":\"" + minutesAfterTheMessage(end)
                    + "\",\"AllDay\":false,\"ResponseStatus\":3,\"BusyStatus\":2}]";
        }
    }

    private record Expected(PresenceMode mode, PresenceCause cause, int since) {
    }

    private record PresenceRow(String name, Act before, Meeting meeting, Act since, int settledAfter, Expected expected) {

        @Override
        public String toString() {
            return name;
        }
    }
}
