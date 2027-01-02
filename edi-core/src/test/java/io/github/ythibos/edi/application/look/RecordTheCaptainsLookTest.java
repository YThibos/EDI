package io.github.ythibos.edi.application.look;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.domain.look.CaptainsLook;
import io.github.ythibos.edi.domain.look.LookSource;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.testing.TestHome;

class RecordTheCaptainsLookTest {

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHome() throws IOException {
        home = TestHome.in(directory).registering("projects:\n  - name: harness\n    validation: edi\n    base: main\n");
    }

    @Test
    void recordsTheLookAtTheSitrepShownInATurnTheCaptainTyped() {
        UUID session = startedSession();
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "How is the lamp?", null);
        home.clock().advance(Duration.ofMinutes(2));

        home.primaryHooks().sitrepShown(session);

        assertThat(home.captainsLooks().latest()).contains(new CaptainsLook(LookSource.REPORT, home.clock().now()));
    }

    @Test
    void recordsTheLookAtTheSitrepShownInATypedTurnAfterAWakeWasTakenIntoIt() {
        UUID session = startedSession();
        home.primaryHooks().promptSubmitted(session, null, new PromptId("lamp"), "How is the lamp?", null);
        home.primaryHooks().promptSubmitted(session, null, new PromptId("lamp"), "<task-notification>a background job ended</task-notification>", null);
        home.clock().advance(Duration.ofMinutes(2));

        home.primaryHooks().sitrepShown(session);

        assertThat(home.captainsLooks().latest()).contains(new CaptainsLook(LookSource.REPORT, home.clock().now()));
    }

    @Test
    void recordsNoLookForASitrepShownInATurnAWakeOrANoticeBegan() {
        UUID session = startedSession();
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, OperationalText.marked("a worker reported done"), null);
        home.primaryHooks().sitrepShown(session);
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "<task-notification>a background job ended</task-notification>", null);
        home.primaryHooks().sitrepShown(session);

        assertThat(home.captainsLooks().latest()).isEmpty();
    }

    @Test
    void recordsNoLookForASitrepShownInATurnThatBeganAfterTheTypedOneEnded() {
        UUID session = startedSession();
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "How is the lamp?", null);
        home.primaryHooks().sitrepShown(session);
        CaptainsLook shown = home.captainsLooks().latest().orElseThrow();
        home.clock().advance(Duration.ofMinutes(10));
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, OperationalText.marked("a worker reported done"), null);

        home.primaryHooks().sitrepShown(session);

        assertThat(home.captainsLooks().latest()).contains(shown);
    }

    @Test
    void recordsTheLookAtTheConsolePageInView() {
        home.clock().advance(Duration.ofMinutes(5));

        CaptainsLook look = home.recordTheCaptainsLook().ofTheConsolePageInView();

        assertThat(look).isEqualTo(new CaptainsLook(LookSource.PAGE, home.clock().now()));
        assertThat(home.captainsLooks().latest()).contains(look);
    }

    @Test
    void keepsOnlyTheLastLookWhereverTheCaptainLooked() {
        UUID session = startedSession();
        home.primaryHooks().promptSubmitted(session, null, PromptId.UNNAMED, "How is the lamp?", null);
        home.primaryHooks().sitrepShown(session);
        home.clock().advance(Duration.ofMinutes(1));

        home.recordTheCaptainsLook().ofTheConsolePageInView();

        assertThat(home.captainsLooks().latest()).contains(new CaptainsLook(LookSource.PAGE, home.clock().now()));
    }

    private UUID startedSession() {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        return session;
    }
}
