package io.github.ythibos.edi.web.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;

import io.github.ythibos.edi.domain.primary.PrimarySession;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.primary.SessionProcess;
import io.github.ythibos.edi.domain.primary.Standing;
import io.github.ythibos.edi.testing.RecordingSpeech;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TestProcesses;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.access.Caller;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Tag("adapter")
class SessionOpenInTwoCopiesTest {

    private static final UUID SESSION = UUID.fromString("7f5e8c0a-3b1d-4c52-9a6e-2d4f8b1c0e93");
    private static final UUID ANOTHER_SESSION = UUID.fromString("0f6c3b2a-0000-4000-8000-00000000c0de");
    private static final String TRANSCRIPT = "/transcripts/primary.jsonl";
    private static final String TYPED = "How is the lamp?";
    private static final String WAKE = "<task-notification>fit-lamp#1 is done</task-notification>";

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    private final JsonMapper json = new JsonMapper();
    private TestHome home;
    private AfterTheAnswer afterTheAnswer;
    private HookController controller;
    private Process older;
    private Process newer;

    @BeforeEach
    void openTheSessionInTwoCopies() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        afterTheAnswer = new AfterTheAnswer();
        controller = new HookController(home.workerHooks(), home.reportReview(), home.primaryHooks(), home.guardToolCall(), new MessageNotes(List.of()),
                home.openTheSitrepAtSessionStart(null), home.sessionStartDigest(), PresenterFixtures.sessionStartDigestText(), home.undeliveredAnswers(),
                home.speakFinishedReplies(new RecordingSpeech(TestHome.START)), home.showTheMessageReadOn(home.showTheVisor()), home.checkTheExchange(), afterTheAnswer, json);
        older = claude();
        newer = claude();
        started(SESSION, older);
        started(SESSION, newer);
    }

    @AfterEach
    void endTheWorkAfterTheAnswers() throws InterruptedException {
        afterTheAnswer.close();
        gone(older);
        gone(newer);
    }

    @Test
    void keepsTheSessionOpenWithItsRoleWhenTheOlderCopyEndsAndTheNewerOneRuns() throws Exception {
        ended(SESSION, older.pid());
        gone(older);

        assertThat(recorded().isEnded()).isFalse();
        assertThat(standing()).isEqualTo(Standing.PRIMARY);
    }

    @Test
    void keepsTheSessionOpenWhenTheOlderCopyEndsAfterANoticeArrivedInIt() {
        typed(newer.pid());
        prompted(older.pid(), WAKE);

        ended(SESSION, older.pid());

        assertThat(recorded().isEnded()).isFalse();
        assertThat(recorded().process().pid()).isEqualTo(newer.pid());
    }

    @Test
    void endsTheSessionWhenTheNewerCopyEnds() {
        ended(SESSION, newer.pid());

        assertThat(recorded().isEnded()).isTrue();
        assertThat(standing()).isEqualTo(Standing.UNCLAIMED);
    }

    @Test
    void endsTheSessionWhenTheOlderCopyEndsAfterTheNewerOneIsGone() {
        gone(newer);

        ended(SESSION, older.pid());

        assertThat(recorded().isEnded()).isTrue();
    }

    @Test
    void recordsAnEndThatNamesNoProcessOnlyOnceTheRecordedProcessIsGone() {
        ended(SESSION, null);
        boolean endedWhileTheNewerCopyRan = recorded().isEnded();
        gone(newer);
        ended(SESSION, null);

        assertThat(endedWhileTheNewerCopyRan).isFalse();
        assertThat(recorded().isEnded()).isTrue();
    }

    @Test
    void givesTheRoleToTheCopyStillOpenWhenTheCaptainTypesInItAfterTheOtherEnded() {
        ended(SESSION, newer.pid());
        gone(newer);
        started(ANOTHER_SESSION, older);
        Standing beforeTyping = standing();

        typed(older.pid());

        assertThat(beforeTyping).isEqualTo(Standing.STANDBY);
        assertThat(recorded().isEnded()).isFalse();
        assertThat(recorded().process().pid()).isEqualTo(older.pid());
        assertThat(standing()).isEqualTo(Standing.PRIMARY);
    }

    @Test
    void refusesTheEndedSessionWithAWayBackThatWorksWhetherAnotherSessionHoldsTheRoleOrNone() {
        ended(SESSION, newer.pid());
        assertThatThrownBy(() -> home.waitForWakes().requireThePrimary(SESSION)).hasMessageEndingWith("becomes it when the captain types in it.");
        started(ANOTHER_SESSION, older);
        assertThatThrownBy(() -> Caller.holdingTheHomeToken(SESSION, standing()).requirePrimary("edi wait"))
                .hasMessageEndingWith("it becomes the primary again when the captain types in it.");

        typed(older.pid());

        home.waitForWakes().requireThePrimary(SESSION);
        Caller.holdingTheHomeToken(SESSION, standing()).requirePrimary("edi wait");
    }

    @Test
    void namesTheProcessThatHoldsTheSessionAsLongAsOneOfItsCopiesIsKnownToRun() {
        Optional<Long> whileBothRun = pidHoldingTheSession();
        ended(SESSION, newer.pid());
        Optional<Long> onceTheNewerEnded = pidHoldingTheSession();
        prompted(older.pid(), WAKE);
        Optional<Long> onceTheOlderWasHeardFrom = pidHoldingTheSession();
        gone(older);

        assertThat(whileBothRun).contains(newer.pid());
        assertThat(onceTheNewerEnded).isEmpty();
        assertThat(onceTheOlderWasHeardFrom).contains(older.pid());
        assertThat(pidHoldingTheSession()).isEmpty();
    }

    @Test
    void givesTheRoleToTheSessionTypedInAfterItsEndWhenItsHooksNameNoProcess() {
        ended(SESSION, newer.pid());
        gone(newer);

        typed(null);

        assertThat(recorded().isEnded()).isFalse();
        assertThat(standing()).isEqualTo(Standing.PRIMARY);
    }

    @Test
    void leavesTheSessionEndedWhenOnlyANoticeArrivesInTheCopyStillOpen() {
        ended(SESSION, newer.pid());
        gone(newer);

        prompted(older.pid(), WAKE);

        assertThat(recorded().isEnded()).isTrue();
        assertThat(standing()).isEqualTo(Standing.UNCLAIMED);
    }

    @Test
    void leavesTheSessionEndedWhenAMessageTypedBeforeTheEndIsFoundOutAfterIt() {
        home.runtime().transcriptRecordsTheNextPromptAs(RecordedSource.NOT_YET_WRITTEN);
        prompted(newer.pid(), TYPED);
        ended(SESSION, newer.pid());

        toolCalled(older.pid());

        assertThat(home.captainMessages().sentIn(SESSION).lastTyped()).isPresent();
        assertThat(recorded().isEnded()).isTrue();
    }

    private Process claude() throws IOException {
        return processes.register(new ProcessBuilder("sleep", "60").start());
    }

    private static void gone(Process claude) {
        claude.destroyForcibly();
        assertThat(TestProcesses.awaitExit(claude.toHandle())).isTrue();
    }

    private void started(UUID session, Process claude) {
        hook("session-start", claude.pid(), payloadOf(session).put("source", "startup"));
    }

    private void ended(UUID session, Long claudePid) {
        home.clock().advance(Duration.ofSeconds(5));
        hook("session-end", claudePid, payloadOf(session).put("reason", "other"));
    }

    private void typed(Long claudePid) {
        home.clock().advance(Duration.ofSeconds(5));
        home.runtime().transcriptRecordsTheNextPromptAs(RecordedSource.NOT_YET_WRITTEN);
        prompted(claudePid, TYPED);
        toolCalled(claudePid);
    }

    private void prompted(Long claudePid, String text) {
        hook("user-prompt-submit", claudePid, payloadOf(SESSION).put("prompt", text).put("prompt_id", "turn"));
    }

    private void toolCalled(Long claudePid) {
        home.runtime().transcriptHoldsTheEntryOfTheMessage(TYPED, RecordedSource.TYPED_BY_A_PERSON);
        hook("pre-tool-use", claudePid, payloadOf(SESSION).put("tool_name", "Read"));
    }

    private void hook(String event, Long claudePid, ObjectNode payload) {
        controller.hook(event, payload, new Caller.Primary(SESSION), claudePid, null, "edi-up-no-board", new MockHttpServletRequest("POST", "/api/hooks/" + event));
    }

    private ObjectNode payloadOf(UUID session) {
        return json.createObjectNode().put("session_id", session.toString()).put("transcript_path", TRANSCRIPT);
    }

    private PrimarySession recorded() {
        return home.primarySessionStore().get(SESSION).orElseThrow();
    }

    private Optional<Long> pidHoldingTheSession() {
        return home.primarySessions().processHolding(SESSION).map(SessionProcess::pid);
    }

    private Standing standing() {
        return home.primarySessions().standingOf(SESSION);
    }
}
