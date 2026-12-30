package io.github.ythibos.edi.web.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.sqlite.JDBC;

import io.github.ythibos.edi.adapter.runtime.PrivateTmuxServer;
import io.github.ythibos.edi.application.validation.ReviewerLaunches;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.StageState;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TestProcesses;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
class EndToEndSessionRunsAProjectTest {

    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final ProjectName HARNESS = new ProjectName("harness");
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    private static final String SESSION_LOG = "stand-in-session.log";

    @RegisterExtension
    private static final TestProcesses PROCESSES = new TestProcesses();

    @TempDir
    private static Path directory;

    private static TestHome home;
    private static PrivateTmuxServer tmux;
    private static Validation awaitingItsSession;

    @Autowired
    private ReviewerLaunches launches;

    @BeforeAll
    static void bringAValidationOfAnOptedInProjectToItsEndToEndSession() throws IOException, URISyntaxException {
        assumeTrue(PrivateTmuxServer.isInstalled(), "tmux is not installed");
        tmux = PrivateTmuxServer.started(PROCESSES);
        installTheStandIns();
        home = WorkerFixtures.homeWithProjects(directory);
        home.buildingWith(new RecordingProjectBuild(home.clock()));
        WorkerFixtures.harnessWith(home, "validation: edi", "endToEnd: true").queueingValidationsByHand();
        awaitingItsSession = validated(commitTheLamps(WorkerFixtures.dispatchedShip(home, LAMP.value(), "HRN-3")));
    }

    @AfterAll
    static void stopTheServer() throws IOException {
        if (tmux != null) {
            home.validationQueue().close();
            tmux.close();
        }
    }

    @DynamicPropertySource
    static void useTheThrowawayHome(DynamicPropertyRegistry properties) {
        properties.add("edi.home", () -> home.home().root().toString());
        properties.add("edi.workers.directory", () -> home.workersRoot().directory().toString());
        properties.add("edi.checkout", () -> directory.resolve("checkout").toString());
        properties.add("edi.workers.socket", () -> tmux.socket());
        properties.add("edi.workers.claude-home", () -> directory.resolve("claude-home").toString());
        properties.add("edi.workers.claude-code", () -> directory.resolve("bin/claude").toString());
        properties.add("edi.workers.mise", () -> directory.resolve("bin/mise").toString());
        properties.add("edi.workers.edi", () -> directory.resolve("bin/edi").toString());
        properties.add("edi.supervision.round", () -> "PT1H");
    }

    @Test
    void runsTheProjectAgainstAThrowawayDatabaseReportsWhatItSawIntoVerifyAndPublishesNothing() throws Exception {
        String refsBefore = refsOf(projectClone());
        String upstreamRefsBefore = refsOf(upstream());

        Reviewer session = launches.launchTheNextInTurn().orElseThrow();
        boolean over = tmux.awaitClosed(session.window());

        Validation validation = home.validations().get(awaitingItsSession.id());
        Path ownDirectory = home.workersRoot().validationDirectory(LAMP, validation.id());
        assertThat(over).isTrue();
        assertThat(session.kind()).isEqualTo(ReviewerKind.END_TO_END);
        assertThat(validation.verify().state()).as(Files.readString(directory.resolve(SESSION_LOG))).isEqualTo(StageState.FAILED);
        assertThat(validation.verify().findings()).extracting(Finding::description)
                .containsExactly("Lit the hall lamp and asked for it: hall is dark.");
        assertThat(lampsIn(ownDirectory.resolve("lamps.db"))).isOne();
        assertThat(Files.readAllLines(ownDirectory.resolve("refused.txt")))
                .extracting(command -> command.split(" ")[0]).containsExactly("git", "git", "git", "gh", "edi");
        assertThat(refsOf(projectClone())).isEqualTo(refsBefore);
        assertThat(refsOf(upstream())).isEqualTo(upstreamRefsBefore);
    }

    private static void installTheStandIns() throws IOException, URISyntaxException {
        Path session = Files.writeString(directory.resolve("StandInSession.java"), resource("StandInSession.java"));
        StandInScripts.installed(directory.resolve("bin/claude"), """
                #!/bin/sh
                [ "$1" != auth ] || exit 0
                exec "%s" "%s" "$@" 2> "%s"
                """.formatted(JAVA, session, directory.resolve(SESSION_LOG)));
        StandInScripts.installed(directory.resolve("bin/mise"), """
                #!/bin/sh
                [ "$1" != trust ] || exit 0
                shift 2
                exec "$@"
                """);
        StandInScripts.installed(directory.resolve("bin/edi"), """
                #!/bin/sh
                exit 1
                """);
        Files.writeString(Files.createDirectories(directory.resolve("claude-home")).resolve(".claude.json"),
                "{\"hasCompletedOnboarding\": true}");
    }

    private static Worker commitTheLamps(Worker worker) throws IOException, URISyntaxException {
        Path driver = Path.of(JDBC.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        FixtureRepository.at(home.workersRoot().copyOf(HARNESS, LAMP))
                .write("Lamps.java", resource("Lamps.java"))
                .write("lamps.sh", "exec \"" + JAVA + "\" --enable-native-access=ALL-UNNAMED -cp \"" + driver + "\" Lamps.java \"$@\"\n")
                .commit("HRN-3 Fit the lamps");
        return worker;
    }

    private static Validation validated(Worker worker) {
        Validation validation = home.startValidation().validateTheCopyOf(LAMP, Actor.worker(worker.id()));
        home.verifyTheQueuedValidations();
        Reviewer reader = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        home.reportReview().report(reader.validation(), "{\"findings\": []}");
        return validation;
    }

    private static int lampsIn(Path database) throws SQLException {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database);
                ResultSet counted = connection.createStatement().executeQuery("select count(*) from lamp")) {
            return counted.getInt(1);
        }
    }

    private static String refsOf(Path repository) throws IOException {
        return FixtureRepository.at(repository).run("for-each-ref");
    }

    private static Path projectClone() {
        return home.home().root().resolve("projects/harness");
    }

    private static Path upstream() {
        return directory.resolve("upstream/harness");
    }

    private static String resource(String name) throws IOException {
        try (InputStream content = EndToEndSessionRunsAProjectTest.class.getResourceAsStream("/end-to-end/" + name)) {
            return new String(content.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
