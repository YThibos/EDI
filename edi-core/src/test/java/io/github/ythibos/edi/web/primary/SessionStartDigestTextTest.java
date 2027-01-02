package io.github.ythibos.edi.web.primary;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.plan.PlanDraft;
import io.github.ythibos.edi.domain.plan.PlanGo;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.SliceDraft;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskStage;
import io.github.ythibos.edi.testing.Intakes;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;

class SessionStartDigestTextTest {

    @TempDir
    private Path directory;

    @Test
    void theMemoryLineNamesTheExpiredAndTheUnticketedWorkarounds() throws IOException {
        TestHome home = TestHome.in(directory).writing("memory/learnings.md", """
                # Learnings

                - Queue the next step before the merge until EDI-69.
                - Book the worklog by hand until EDI-99.
                - Light the harbour lamps by hand until EDI-70.
                """);
        home.storing(List.of(WorkerFixtures.queuedShip("queue-next", "edi", "EDI-69"), WorkerFixtures.queuedShip("light-lamps", "edi", "EDI-70")));
        home.markDone(new TaskId("queue-next"));

        assertThat(memoryLineOf(home)).endsWith(" now. Workarounds in learnings.md: 1 expired and 1 unticketed;"
                + " /stow deletes an expired one and gives an unticketed one a ticket or a date.");
    }

    @Test
    void theMemoryLineSaysNothingOfWorkaroundsWhenNoneIsToCurate() throws IOException {
        TestHome home = TestHome.in(directory).writing("memory/learnings.md", "- Links open with Shift and a click (2026-10-15).\n");

        assertThat(memoryLineOf(home)).endsWith(" now.").doesNotContain("Workarounds");
    }

    @Test
    void saysFirstThatTheAnchorIsMissingAndHowToLoadItWhenTheSessionStartedOutsideTheHome() throws IOException {
        TestHome home = preparedHome();
        Path elsewhere = Files.createDirectories(directory.resolve("elsewhere"));

        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), elsewhere));

        assertThat(digest.lines().skip(1).limit(2)).containsExactly("The anchor is not in this session: Claude Code loads it, as the"
                + " edi-primary output style the primary's settings name, only for a session started in " + home.home().root() + ". Read "
                + home.home().root().resolve(".claude/output-styles/edi-primary.md") + " now and hold to every line of it, and tell the captain"
                + " this session runs without its anchor until edi up starts the primary again.", confirmationOfTheAnchorIn(home));
    }

    @Test
    void saysFirstThatTheSessionHoldsAnOlderAnchorAndPointsAtTheCheckoutsCurrentOne() throws IOException {
        TestHome home = TestHome.in(directory.resolve("home"))
                .writing(".claude/output-styles/edi-primary.md", "---\nname: edi-primary\n---\n\n# EDI: the primary's anchor\n\nYou are an older E.D.I.\n")
                .writing("checkout/claude/primary/CLAUDE.md", "# EDI: the primary's anchor\n\nYou are E.D.I.\n");

        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));

        assertThat(digest.lines().skip(1).limit(2)).containsExactly("This session holds an older anchor than the core's: the edi-primary output style at "
                + home.home().root().resolve(".claude/output-styles/edi-primary.md") + " predates the core's build, and a compaction or a new start loads"
                + " that older anchor again until edi up refreshes it. Read " + home.home().root().resolve("checkout/claude/primary/CLAUDE.md")
                + " now and hold to every line of it.", confirmationReading(home.home().root().resolve("checkout/claude/primary/CLAUDE.md")));
    }

    @Test
    void asksForEdiUpWhenTheSessionHoldsAnOlderAnchorAndNoCheckoutHoldsTheCurrentOne() throws IOException {
        TestHome home = TestHome.in(directory.resolve("home"))
                .writing(".claude/output-styles/edi-primary.md", "---\nname: edi-primary\n---\n\n# EDI: the primary's anchor\n\nYou are an older E.D.I.\n");

        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));

        assertThat(digest.lines().skip(1).findFirst().orElseThrow()).startsWith("This session holds an older anchor than the core's: ")
                .endsWith(" The core finds no checkout of its anchor to read, so tell the captain and ask for edi up, which writes the current one into"
                        + " the output style.");
        assertThat(digest.lines().skip(2).findFirst().orElseThrow()).isEqualTo("Confirm that this session's system prompt holds the heading"
                + " \"# EDI: the primary's anchor\"; if it does not, tell the captain at once this session runs without its anchor, for a primary never"
                + " works unaware.");
    }

    @Test
    void saysFirstThatEdiUpHasNotWrittenTheAnchorAndPointsAtTheCheckoutsWhenASessionInTheHomeFindsNoOutputStyle() throws IOException {
        TestHome home = TestHome.in(directory.resolve("home")).writing("checkout/claude/primary/CLAUDE.md", "# EDI: the primary's anchor\n\nYou are E.D.I.\n");

        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));

        assertThat(digest.lines().skip(1).limit(2)).containsExactly("The edi-primary output style at "
                + home.home().root().resolve(".claude/output-styles/edi-primary.md") + " does not carry the anchor yet, so Claude Code has none to load for"
                + " this session until edi up writes it. Read " + home.home().root().resolve("checkout/claude/primary/CLAUDE.md")
                + " now and hold to every line of it.", confirmationReading(home.home().root().resolve("checkout/claude/primary/CLAUDE.md")));
        assertThat(digest).doesNotContain("only for a session started in", "if it does not, read " + home.home().root().resolve(".claude"));
    }

    @Test
    void asksOnlyForTheSessionsOwnConfirmationOfTheAnchorWhenTheSessionHoldsIt() throws IOException {
        TestHome home = preparedHome();

        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));

        assertThat(digest).startsWith("EDI session-start digest\n" + confirmationOfTheAnchorIn(home) + "\nNo session holds the primary role")
                .doesNotContain("The anchor is not in this session");
    }

    @Test
    void asksAStandbySessionForTheSameConfirmation() throws IOException {
        TestHome home = preparedHome();
        UUID primary = UUID.randomUUID();
        UUID standby = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().promptSubmitted(primary, null, PromptId.UNNAMED, "Status?", null);
        home.primaryHooks().sessionStarted(standby, null, SessionSource.LAUNCH);

        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(standby, home.home().root()));

        assertThat(digest).startsWith("EDI session-start digest\n" + confirmationOfTheAnchorIn(home) + "\nThis session is standby");
    }

    @Test
    void asksForTheWakeStreamWithNothingInFlightExceptInAStandbySession() throws IOException {
        TestHome home = preparedHome();
        UUID primary = UUID.randomUUID();
        UUID standby = UUID.randomUUID();
        home.primaryHooks().sessionStarted(primary, null, SessionSource.LAUNCH);
        home.primaryHooks().sessionStarted(standby, null, SessionSource.LAUNCH);

        String forThePrimary = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(primary, home.home().root()));
        String forTheStandby = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(standby, home.home().root()));

        assertThat(forThePrimary).endsWith("\nKeep one wake stream from this session's first turn on: edi wait --follow alone with the Monitor tool.\n");
        assertThat(forTheStandby).doesNotContain("edi wait --follow");
    }

    private static String confirmationOfTheAnchorIn(TestHome home) {
        return confirmationReading(home.home().root().resolve(".claude/output-styles/edi-primary.md"));
    }

    private static String confirmationReading(Path anchorFile) {
        return "Confirm that this session's system prompt holds the heading \"# EDI: the primary's anchor\"; if it does not, read " + anchorFile
                + " at once and tell the captain this session runs without its anchor, for a primary never works unaware.";
    }

    private TestHome preparedHome() throws IOException {
        TestHome home = TestHome.in(directory.resolve("home"));
        home.prepareThePrimary(Files.createDirectories(directory.resolve("checkout"))).prepare();
        return home;
    }

    @Test
    void offersTheWeeklyGardeningRoundOnMondayFromTheWeeklyUsageResetOn() throws IOException {
        TestHome home = TestHome.in(directory);
        home.clock().advance(Duration.between(TestHome.START, Instant.parse("2026-10-19T08:59:00Z")));

        assertThat(digestOf(home)).doesNotContain("gardening");
        home.clock().advance(Duration.ofMinutes(1));
        assertThat(digestOf(home)).contains("\nIt is Monday after the weekly usage reset: offer the captain the weekly gardening round,"
                + " the upkeep check included (gardening).\n");
    }

    @Test
    void showsAPlanWhoseSliceIsReadyForReviewAsOneCardStandingStillOnTheCaptain() throws IOException {
        TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
        home.addPlan().add(harbourPlan(1), Actor.PRIMARY);
        home.putAt(new TaskId("fit-the-lamp"), TaskStage.READY);
        home.deliveries().save(Delivery.of(new TaskId("fit-the-lamp"), openRequest(), new BaseBranch("main"), TestHome.START));
        home.clock().advance(Duration.ofDays(3));

        String digest = digestOf(home);

        assertThat(digest).contains("\n  review  fit-the-lamp  " + openRequest().address().url() + "\n")
                .contains("\nAt work (0)\n")
                .contains("\nStanding still (1)\n  HRN-40 plan 0 of 3 landed  waits on you for 3 days\n");
    }

    @Test
    void showsAPlanThatWaitsOnNobodyAsOneCardStandingStillWithItsOngoingSlicesAndMarksItStaleAfterADay() throws IOException {
        TestHome home = TestHome.in(directory).registering(Intakes.REGISTRY);
        home.addPlan().add(harbourPlan(2), Actor.PRIMARY);
        home.markDone(new TaskId("fit-the-lamp"));
        home.putInFlight(new TaskId("paint-the-lamp"));
        home.clock().advance(Duration.ofHours(25));

        assertThat(digestOf(home)).contains("\nAt work (0)\n")
                .contains("\nStanding still (1)\n  HRN-40 plan 1 of 3 landed  waits on nobody for 25 hours, stale\n    working  paint-the-lamp\n");
    }

    private static PlanDraft harbourPlan(int capacity) {
        PlanHeading heading = new PlanHeading(WorkKey.parse("HRN-40"), "Light the harbour", new ProjectName("harness"), "docs/research/HRN-40-plan.md",
                PlanGo.named("D44"), capacity, null);
        return new PlanDraft(heading, List.of(
                new SliceDraft(1, "Fit the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-41"), "", null),
                new SliceDraft(2, "Paint the lamp", CategoryId.IMPLEMENTATION, WorkKey.parse("HRN-42"), "", null),
                new SliceDraft(3, "Oil the gate", CategoryId.MECHANICAL, WorkKey.parse("HRN-43"), "", null)));
    }

    private static MergeRequestView openRequest() {
        MergeRequestAddress address = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITLAB, "forge.example.org", "team/harness"), 5);
        return new MergeRequestView(address, MergeRequestState.OPEN, false, "feature/HRN-41", "main", "2222", HeadChecks.UNDECIDED, Mergeability.UNDECIDED,
                null, null, List.of());
    }

    private static String memoryLineOf(TestHome home) {
        return digestOf(home).lines().filter(line -> line.startsWith("Startup memory")).findFirst().orElseThrow();
    }

    private static String digestOf(TestHome home) {
        return PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));
    }
}
