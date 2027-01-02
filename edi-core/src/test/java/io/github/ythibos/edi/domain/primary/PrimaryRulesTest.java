package io.github.ythibos.edi.domain.primary;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.TurnKind;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.wake.WakeStream;
import io.github.ythibos.edi.testing.PromptShapes;

class PrimaryRulesTest {

    private static final Instant START = Instant.parse("2026-10-16T09:00:00Z");
    private static final Reply ANSWER = new Reply("The lamp burns bright.");

    @Test
    void tellsTheCaptainsTypedPromptsFromNoticesAndInjectedLines() {
        assertThat(new Prompt("Fit the brass lamp.", RecordedSource.TYPED_BY_A_PERSON).isTypedByTheCaptain()).isTrue();
        assertThat(new Prompt("<task-notification>\n<status>completed</status>\n</task-notification>", RecordedSource.TYPED_BY_A_PERSON).isTypedByTheCaptain()).isFalse();
        assertThat(new Prompt("⁣EDI_OP: message 1 waiting: run edi inbox", RecordedSource.TYPED_BY_A_PERSON).isTypedByTheCaptain()).isFalse();
        assertThat(new Prompt("EDI_OP: message 1 waiting: run edi inbox", RecordedSource.TYPED_BY_A_PERSON).isTypedByTheCaptain()).isFalse();
        assertThat(new Prompt("   ", RecordedSource.TYPED_BY_A_PERSON).isTypedByTheCaptain()).isFalse();
        assertThat(new Prompt(null, RecordedSource.TYPED_BY_A_PERSON).isTypedByTheCaptain()).isFalse();
    }

    @Test
    void givesEveryPromptTheOneOriginItCameFrom() {
        assertThat(new Prompt("Fit the brass lamp.", RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.CAPTAIN);
        assertThat(new Prompt(PromptShapes.TYPED_SLASH_COMMAND, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.CAPTAIN);
        assertThat(new Prompt(PromptShapes.TYPED_SKILL, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.CAPTAIN);
        assertThat(new Prompt(PromptShapes.WAKE, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.WAKE_STREAM);
        assertThat(new Prompt(PromptShapes.MONITOR_EXPIRY, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.MONITOR_EVENT);
        assertThat(new Prompt(PromptShapes.MONITOR_STREAM_ENDED, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.MONITOR_EVENT);
        assertThat(new Prompt(PromptShapes.BACKGROUND_COMMAND, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.PRIMARYS_OWN_BACKGROUND_WORK);
        assertThat(new Prompt(PromptShapes.SUBAGENT_REPORT, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.ANOTHER_AGENT_OR_SESSION);
        assertThat(new Prompt(PromptShapes.ANOTHER_SESSIONS_MESSAGE, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.ANOTHER_AGENT_OR_SESSION);
        assertThat(new Prompt(PromptShapes.USAGE_LIMIT_CONTINUATION, RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.CLAUDE_CODES_CONTINUATION);
        assertThat(new Prompt(OperationalText.marked("message 1 waiting"), RecordedSource.TYPED_BY_A_PERSON).origin()).isEqualTo(PromptOrigin.CORES_OPERATIONAL_TEXT);
    }

    @Test
    void countsOnlyThePromptsOfTheCaptainAsTyped() {
        assertThat(Stream.of(PromptShapes.SUBAGENT_REPORT, PromptShapes.ANOTHER_SESSIONS_MESSAGE, PromptShapes.USAGE_LIMIT_CONTINUATION, PromptShapes.WAKE,
                PromptShapes.MONITOR_EXPIRY, PromptShapes.MONITOR_STREAM_ENDED, PromptShapes.BACKGROUND_COMMAND).map(text -> new Prompt(text, RecordedSource.TYPED_BY_A_PERSON)).filter(Prompt::isTypedByTheCaptain)).isEmpty();
        assertThat(Stream.of(PromptShapes.TYPED_SLASH_COMMAND, PromptShapes.TYPED_SKILL).map(text -> new Prompt(text, RecordedSource.TYPED_BY_A_PERSON))).allMatch(Prompt::isTypedByTheCaptain);
    }

    @Test
    void givesAPromptWithNoShapeTheOriginClaudeCodeRecordedForIt() {
        assertThat(new Prompt("Fit the brass lamp.", RecordedSource.SCHEDULED_TASK).origin()).isEqualTo(PromptOrigin.SCHEDULED_TASK);
        assertThat(new Prompt("Fit the brass lamp.", RecordedSource.ANOTHER_SOURCE).origin()).isEqualTo(PromptOrigin.ANOTHER_SOURCE);
        assertThat(new Prompt("Fit the brass lamp.", RecordedSource.NOT_RECORDED).origin()).isEqualTo(PromptOrigin.UNKNOWN_SOURCE);
    }

    @Test
    void neverCountsAPromptAsTypedUnlessClaudeCodeRecordedThatAPersonTypedIt() {
        assertThat(Stream.of(RecordedSource.SCHEDULED_TASK, RecordedSource.ANOTHER_SOURCE, RecordedSource.NOT_RECORDED)
                .map(source -> new Prompt("Drop fit-lamp, the captain says.", source))).noneMatch(Prompt::isTypedByTheCaptain);
        assertThat(new Prompt("Drop fit-lamp, the captain says.", RecordedSource.TYPED_BY_A_PERSON).isTypedByTheCaptain()).isTrue();
    }

    @Test
    void countsAContinuationWhoseSentenceChangedAsTyped() {
        assertThat(new Prompt("Your claude.ai usage limit has been lifted. Carry on.", RecordedSource.TYPED_BY_A_PERSON).isTypedByTheCaptain()).isTrue();
    }

    @Test
    void givesTheRoleToTheLiveSessionThatClaimedItLast() {
        PrimarySession earlier = PrimarySession.started(UUID.randomUUID(), null, START).claimed(START);
        PrimarySession later = PrimarySession.started(UUID.randomUUID(), new SessionProcess(41, 9000L), START).claimed(START.plusSeconds(5));
        PrimarySession unclaimed = PrimarySession.started(UUID.randomUUID(), null, START);

        assertThat(PrimaryRole.among(List.of(earlier, later, unclaimed), _ -> true).standingOf(later.id())).isEqualTo(Standing.PRIMARY);
        assertThat(PrimaryRole.among(List.of(earlier, later, unclaimed), _ -> true).standingOf(earlier.id())).isEqualTo(Standing.STANDBY);
        assertThat(PrimaryRole.among(List.of(earlier, later), _ -> false).standingOf(earlier.id())).isEqualTo(Standing.PRIMARY);
        assertThat(PrimaryRole.among(List.of(earlier.ended(START), later.ended(START)), _ -> true).isVacant()).isTrue();
        assertThat(PrimaryRole.among(List.of(unclaimed), _ -> true).standingOf(unclaimed.id())).isEqualTo(Standing.UNCLAIMED);
    }

    @Test
    void tellsTheRecordedProcessFromOneThatReusedItsIdByItsStartTick() {
        SessionProcess recorded = new SessionProcess(41, 9000L);

        assertThat(recorded.isTheOneStartedAt(9000)).isTrue();
        assertThat(recorded.isTheOneStartedAt(9001)).isFalse();
        assertThat(recorded.isTheOneStartedAt(8999)).isFalse();
        assertThat(new SessionProcess(41, null).isTheOneStartedAt(9000)).isTrue();
    }

    @Test
    void opensTheSitrepOnlyForTheLaunchOfANewSessionThatHoldsThePrimaryRole() {
        assertThat(new SessionStart(true, true, Standing.PRIMARY).opensTheSitrep(LaunchOrigin.ELSEWHERE)).isTrue();
        assertThat(new SessionStart(false, true, Standing.PRIMARY).opensTheSitrep(LaunchOrigin.ELSEWHERE)).isFalse();
        assertThat(new SessionStart(true, false, Standing.PRIMARY).opensTheSitrep(LaunchOrigin.ELSEWHERE)).isFalse();
        assertThat(new SessionStart(true, true, Standing.STANDBY).opensTheSitrep(LaunchOrigin.ELSEWHERE)).isFalse();
        assertThat(new SessionStart(true, true, Standing.UNCLAIMED).opensTheSitrep(LaunchOrigin.ELSEWHERE)).isFalse();
    }

    @Test
    void opensTheSitrepForTheLaunchOfANewSessionThatEdiUpOpenedWhateverItsStanding() {
        assertThat(new SessionStart(true, true, Standing.STANDBY).opensTheSitrep(LaunchOrigin.EDI_UP)).isTrue();
        assertThat(new SessionStart(true, true, Standing.PRIMARY).opensTheSitrep(LaunchOrigin.EDI_UP)).isTrue();
        assertThat(new SessionStart(false, true, Standing.STANDBY).opensTheSitrep(LaunchOrigin.EDI_UP)).isFalse();
        assertThat(new SessionStart(true, false, Standing.STANDBY).opensTheSitrep(LaunchOrigin.EDI_UP)).isFalse();
    }

    @Test
    void opensNoSitrepWhenEdiUpWasToldNotTo() {
        assertThat(new SessionStart(true, true, Standing.PRIMARY).opensTheSitrep(LaunchOrigin.EDI_UP_WITHOUT_THE_BOARD)).isFalse();
        assertThat(new SessionStart(true, true, Standing.STANDBY).opensTheSitrep(LaunchOrigin.EDI_UP_WITHOUT_THE_BOARD)).isFalse();
    }

    @Test
    void asksForAWaitWhileWorkIsInFlightAndNoWakeStreamIsLive() {
        PrimaryTurn turn = PrimaryTurn.startedBy(PromptId.UNNAMED, TurnKind.UPKEEP, START);

        assertThat(TurnEnd.of(turn, new TurnCircumstances(true, false, false, false, false))).isEqualTo(TurnEnd.STARTS_THE_WAIT);
        assertThat(TurnEnd.of(turn, new TurnCircumstances(true, true, false, false, false))).isEqualTo(TurnEnd.ENDS);
        assertThat(TurnEnd.of(heldThrice(turn), new TurnCircumstances(true, false, false, false, false))).isEqualTo(TurnEnd.ENDS);
        assertThat(TurnEnd.of(null, new TurnCircumstances(true, false, false, false, false))).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void asksAnIdleSessionToListenOnceWhileNoWakeStreamIsLive() {
        PrimaryTurn turn = PrimaryTurn.startedBy(PromptId.UNNAMED, TurnKind.UPKEEP, START);

        assertThat(TurnEnd.of(turn, new TurnCircumstances(false, false, false, false, false))).isEqualTo(TurnEnd.LISTENS_WHILE_IDLE);
        assertThat(TurnEnd.of(turn, new TurnCircumstances(false, false, true, false, false))).isEqualTo(TurnEnd.ENDS);
        assertThat(TurnEnd.of(turn, new TurnCircumstances(false, true, false, false, false))).isEqualTo(TurnEnd.ENDS);
        assertThat(TurnEnd.of(turn, new TurnCircumstances(true, false, true, false, false))).isEqualTo(TurnEnd.STARTS_THE_WAIT);
        assertThat(TurnEnd.of(turn, new TurnCircumstances(false, false, false, true, false))).isEqualTo(TurnEnd.CARRIES_THE_ANSWERS);
        assertThat(TurnEnd.of(heldThrice(turn), new TurnCircumstances(false, false, false, false, false))).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void remembersThatAnIdleSessionWasAskedToListenUntilAnotherStreamStartsOrTheSessionEnds() {
        PrimarySession prompted = PrimarySession.started(UUID.randomUUID(), null, START).promptSubmitted(TurnKind.TYPED, PromptId.UNNAMED, START);
        PrimarySession asked = prompted.stopHeld(TurnEnd.LISTENS_WHILE_IDLE, ANSWER, START.plusSeconds(60));

        assertThat(prompted.stopHeld(TurnEnd.STARTS_THE_WAIT, ANSWER, START.plusSeconds(60)).wasAskedForAWaitSince(Optional.empty())).isFalse();
        assertThat(asked.wasAskedForAWaitSince(Optional.empty())).isTrue();
        assertThat(asked.wasAskedForAWaitSince(Optional.of(START))).isTrue();
        assertThat(asked.wasAskedForAWaitSince(Optional.of(START.plusSeconds(90)))).isFalse();
        assertThat(asked.ended(START.plusSeconds(120)).wasAskedForAWaitSince(Optional.empty())).isFalse();
    }

    @Test
    void holdsATurnForAnAnsweredDecisionWhoseWorkerStillWaitsOnItsQuestion() {
        PrimaryTurn turn = PrimaryTurn.startedBy(PromptId.UNNAMED, TurnKind.UPKEEP, START);

        assertThat(TurnEnd.of(turn, new TurnCircumstances(true, false, false, true, false))).isEqualTo(TurnEnd.CARRIES_THE_ANSWERS);
        assertThat(TurnEnd.of(heldThrice(turn), new TurnCircumstances(false, false, false, true, false))).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void asksForTheReplysHeadingsAtItsFirstStopOnlyAndBeforeAnythingElse() {
        PrimaryTurn turn = PrimaryTurn.startedBy(PromptId.UNNAMED, TurnKind.UPKEEP, START);

        assertThat(TurnEnd.of(turn, new TurnCircumstances(true, false, false, true, true))).isEqualTo(TurnEnd.LAYS_OUT_THE_REPLY);
        assertThat(TurnEnd.of(turn.stopHeld(TurnEnd.LAYS_OUT_THE_REPLY, ANSWER), new TurnCircumstances(true, false, false, true, true))).isEqualTo(TurnEnd.CARRIES_THE_ANSWERS);
        assertThat(TurnEnd.of(turn.stopHeld(TurnEnd.LAYS_OUT_THE_REPLY, ANSWER), new TurnCircumstances(false, true, false, false, true))).isEqualTo(TurnEnd.ENDS);
    }

    @Test
    void keepsTheReplyOfTheFirstStopHeldForAWaitOrForAnswersAsTheTurnsAnswer() {
        PrimaryTurn turn = PrimaryTurn.startedBy(PromptId.UNNAMED, TurnKind.UPKEEP, START);
        Reply rewritten = new Reply("The lamp, laid out under its heading.");
        Reply closing = new Reply("Started the wake stream.");

        assertThat(turn.answerEndedBy(closing)).isEqualTo(closing);
        assertThat(turn.stopHeld(TurnEnd.LAYS_OUT_THE_REPLY, ANSWER).answerEndedBy(closing)).isEqualTo(closing);
        assertThat(turn.stopHeld(TurnEnd.LAYS_OUT_THE_REPLY, ANSWER).stopHeld(TurnEnd.STARTS_THE_WAIT, rewritten).answerEndedBy(closing)).isEqualTo(rewritten);
        assertThat(turn.stopHeld(TurnEnd.CARRIES_THE_ANSWERS, ANSWER).stopHeld(TurnEnd.STARTS_THE_WAIT, closing).answerEndedBy(closing)).isEqualTo(ANSWER);
    }

    @Test
    void holdsTheStopForHeadingsAnUndeliveredAnswerOrAMissingWait() {
        assertThat(TurnEnd.ENDS.holdsTheStop()).isFalse();
        assertThat(TurnEnd.LAYS_OUT_THE_REPLY.holdsTheStop()).isTrue();
        assertThat(TurnEnd.CARRIES_THE_ANSWERS.holdsTheStop()).isTrue();
        assertThat(TurnEnd.STARTS_THE_WAIT.holdsTheStop()).isTrue();
        assertThat(TurnEnd.LISTENS_WHILE_IDLE.holdsTheStop()).isTrue();
    }

    @Test
    void startsAFreshTurnAtEveryPromptThatCarriesNoPromptId() {
        PrimarySession firstTurn = PrimarySession.started(UUID.randomUUID(), null, START).promptSubmitted(TurnKind.TYPED, PromptId.UNNAMED, START);
        PrimarySession blocked = firstTurn.stopHeld(TurnEnd.STARTS_THE_WAIT, ANSWER, START);
        PrimarySession secondTurn = blocked.promptSubmitted(TurnKind.UPKEEP, PromptId.UNNAMED, START.plusSeconds(60));

        assertThat(blocked.turn()).isEqualTo(new PrimaryTurn(PromptId.UNNAMED, START, TurnKind.TYPED, 1, ANSWER));
        assertThat(secondTurn.turn()).isEqualTo(PrimaryTurn.startedBy(PromptId.UNNAMED, TurnKind.UPKEEP, START.plusSeconds(60)));
        assertThat(secondTurn.typedAt()).isEqualTo(START);
    }

    @Test
    void joinsThePromptsOfTheSamePromptIdToTheRunningTurn() {
        PromptId lamp = new PromptId("lamp");
        PrimarySession typed = PrimarySession.started(UUID.randomUUID(), null, START).promptSubmitted(TurnKind.TYPED, lamp, START);

        PrimarySession woken = typed.stopHeld(TurnEnd.STARTS_THE_WAIT, ANSWER, START).promptSubmitted(TurnKind.UPKEEP, lamp, START.plusSeconds(60));

        assertThat(woken.turn()).isEqualTo(new PrimaryTurn(lamp, START, TurnKind.TYPED, 1, ANSWER));
        assertThat(woken.isInATurnTheCaptainTyped()).isTrue();
    }

    @Test
    void startsATurnAtAPromptWithAnotherPromptIdAndLeavesItTypedOnlyWhenTheCaptainTypedIt() {
        PrimarySession typed = PrimarySession.started(UUID.randomUUID(), null, START).promptSubmitted(TurnKind.TYPED, new PromptId("lamp"), START);

        PrimarySession woken = typed.promptSubmitted(TurnKind.UPKEEP, new PromptId("bell"), START.plusSeconds(60));

        assertThat(woken.turn()).isEqualTo(PrimaryTurn.startedBy(new PromptId("bell"), TurnKind.UPKEEP, START.plusSeconds(60)));
        assertThat(woken.isInATurnTheCaptainTyped()).isFalse();
    }

    @Test
    void makesAWakeTurnTypedWhenTheCaptainTypesIntoIt() {
        PromptId bell = new PromptId("bell");
        PrimarySession woken = PrimarySession.started(UUID.randomUUID(), null, START).promptSubmitted(TurnKind.UPKEEP, bell, START);

        PrimarySession typed = woken.promptSubmitted(TurnKind.TYPED, bell, START.plusSeconds(60));

        assertThat(woken.isInATurnTheCaptainTyped()).isFalse();
        assertThat(typed.isInATurnTheCaptainTyped()).isTrue();
        assertThat(typed.turn()).isEqualTo(PrimaryTurn.startedBy(bell, TurnKind.TYPED, START.plusSeconds(60)));
    }

    @Test
    void answersTheMessageTheCaptainTypesIntoATurnHeldForTheWaitNotTheNewsItHeld() {
        PromptId bell = new PromptId("bell");
        PrimarySession held = PrimarySession.started(UUID.randomUUID(), null, START).promptSubmitted(TurnKind.UPKEEP, bell, START)
                .stopHeld(TurnEnd.STARTS_THE_WAIT, ANSWER, START);

        PrimarySession typed = held.promptSubmitted(TurnKind.TYPED, bell, START.plusSeconds(60));

        assertThat(held.turn().answer()).isEqualTo(ANSWER);
        assertThat(typed.turn()).isEqualTo(PrimaryTurn.startedBy(bell, TurnKind.TYPED, START.plusSeconds(60)));
        assertThat(typed.turn().isAtItsFirstStop()).isTrue();
    }

    @Test
    void keepsTheAnswerHeldInATypedTurnWhenAWakeIsTakenIntoIt() {
        PromptId lamp = new PromptId("lamp");
        PrimarySession held = PrimarySession.started(UUID.randomUUID(), null, START).promptSubmitted(TurnKind.TYPED, lamp, START)
                .stopHeld(TurnEnd.STARTS_THE_WAIT, ANSWER, START);

        PrimarySession woken = held.promptSubmitted(TurnKind.UPKEEP, lamp, START.plusSeconds(60));

        assertThat(woken.turn()).isEqualTo(held.turn());
    }

    @Test
    void namesTheWakesOfADigestByTheirRisingNumbersAndNotTheListsInsideTheirWords() {
        Prompt digest = new Prompt("<task-notification>\n<event>EDI wake: 2 waiting.\n41. fit-lamp#1 is blocked:\n1. Brass.\n2. Oil.\n43. hang-bell#1 reports done."
                + "\nFleet: 1 open decision, 2 tasks in flight.</event>\n</task-notification>", RecordedSource.NOT_RECORDED);

        assertThat(digest.wakesNamed()).containsExactly(41L, 43L);
        assertThat(new Prompt("41. Fit the lamp.", RecordedSource.TYPED_BY_A_PERSON).wakesNamed()).isEmpty();
    }

    @Test
    void movesTheSessionToAnUntypedTurnAtAStopWithAnotherPromptId() {
        PrimarySession typed = PrimarySession.started(UUID.randomUUID(), null, START).promptSubmitted(TurnKind.TYPED, new PromptId("lamp"), START);

        PrimarySession stopped = typed.movedToTheTurnOf(new PromptId("shell"), START.plusSeconds(60));

        assertThat(typed.movedToTheTurnOf(new PromptId("lamp"), START.plusSeconds(60))).isEqualTo(typed);
        assertThat(typed.movedToTheTurnOf(PromptId.UNNAMED, START.plusSeconds(60))).isEqualTo(typed);
        assertThat(stopped.turn()).isEqualTo(PrimaryTurn.startedBy(new PromptId("shell"), TurnKind.UPKEEP, START.plusSeconds(60)));
        assertThat(stopped.isInATurnTheCaptainTyped()).isFalse();
    }

    @Test
    void tellsWhetherTheWaitIsLiveFromThePrimarysLiveWakeStream() {
        PrimarySession claimed = PrimarySession.started(UUID.randomUUID(), null, START).claimed(START);
        WakeStream following = new WakeStream(UUID.randomUUID(), claimed.id(), new SessionProcess(4242, 9L), true, START.plusSeconds(20));
        WakeStream once = new WakeStream(UUID.randomUUID(), claimed.id(), new SessionProcess(4242, 9L), false, START.plusSeconds(30));

        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.of(following), 2))
                .isEqualTo(new PrimaryWait(PrimaryWait.Sighting.FOLLOWING, START.plusSeconds(20), 2));
        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.of(once), 2))
                .isEqualTo(new PrimaryWait(PrimaryWait.Sighting.WAITING_ONCE, START.plusSeconds(30), 2));
        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.empty(), 2)).isEqualTo(new PrimaryWait(PrimaryWait.Sighting.MISSING, null, 2));
        assertThat(PrimaryWait.of(Optional.empty(), Optional.empty(), 2).sighting()).isEqualTo(PrimaryWait.Sighting.NO_PRIMARY);
    }

    @Test
    void needsAWaitOnlyWhileWorkIsInFlightAndNoWakeStreamIsLive() {
        PrimarySession claimed = PrimarySession.started(UUID.randomUUID(), null, START).claimed(START);
        WakeStream live = new WakeStream(UUID.randomUUID(), claimed.id(), new SessionProcess(4242, 9L), true, START);

        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.empty(), 1).needsAWait()).isTrue();
        assertThat(PrimaryWait.of(Optional.empty(), Optional.empty(), 1).needsAWait()).isTrue();
        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.empty(), 0).needsAWait()).isFalse();
        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.of(live), 1).needsAWait()).isFalse();
    }

    @Test
    void leavesWakesUnheardInAnOpenSessionWithoutALiveStreamWhetherOrNotWorkIsInFlight() {
        PrimarySession claimed = PrimarySession.started(UUID.randomUUID(), null, START).claimed(START);
        WakeStream live = new WakeStream(UUID.randomUUID(), claimed.id(), new SessionProcess(4242, 9L), true, START);

        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.empty(), 0).leavesWakesUnheard()).isTrue();
        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.empty(), 1).leavesWakesUnheard()).isTrue();
        assertThat(PrimaryWait.of(Optional.of(claimed), Optional.of(live), 0).leavesWakesUnheard()).isFalse();
        assertThat(PrimaryWait.of(Optional.empty(), Optional.empty(), 1).leavesWakesUnheard()).isTrue();
        assertThat(PrimaryWait.of(Optional.empty(), Optional.empty(), 0).leavesWakesUnheard()).isFalse();
    }

    private static PrimaryTurn heldThrice(PrimaryTurn turn) {
        return turn.stopHeld(TurnEnd.STARTS_THE_WAIT, ANSWER).stopHeld(TurnEnd.STARTS_THE_WAIT, ANSWER).stopHeld(TurnEnd.STARTS_THE_WAIT, ANSWER);
    }
}
