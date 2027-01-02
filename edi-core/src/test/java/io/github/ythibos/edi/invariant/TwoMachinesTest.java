package io.github.ythibos.edi.invariant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.adapter.home.TimeSettings;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.application.brief.WorkerBriefs;
import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.application.publish.CheckedTerms.CheckedProject;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.publish.DenyListName;
import io.github.ythibos.edi.domain.publish.PublishFinding;
import io.github.ythibos.edi.domain.publish.PublishVerdict;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationOutcome;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.BriefFixtures;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.MachineFixture;
import io.github.ythibos.edi.testing.PrePushHook;
import io.github.ythibos.edi.testing.PrePushHook.HookRun;
import io.github.ythibos.edi.testing.PrePushHook.RunningHook;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.SyntheticSecrets;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.TestProcesses;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.personality.PersonalityText;
import io.github.ythibos.edi.web.report.CaptainReport;
import io.github.ythibos.edi.web.report.ReportWidth;

@DisplayName("4.8 Two machines")
class TwoMachinesTest {

    private static final String REGISTERED = "https://github.com/example-owner/harness.git";
    private static final String DENIED_HOST = "acme-corp.example";
    private static final String CANARY_ADDRESS = "Quillon";
    private static final String CANARY_LINE = "The harbour lamp hums sea shanties ;)";
    private static final String CANARY_FIT = "Only on Tuesdays, and only the cheerful ones.";
    private static final String CAPTAINS_VOICE = """
            identity:
              address: Quillon
            edi-personality:
              humour: 4
              formality: 5
              verbosity: 4
              warmth: 4
              directness: 4
              initiative: 4
              depth: 4
              enthusiasm: 4
              flavour: 4
              examples:
                - said: The harbour lamp hums sea shanties ;)
                  fit: "Only on Tuesdays, and only the cheerful ones."
                  traits: [humour]
                  added: 2026-12-18
            """;
    private static final String TOKEN = SyntheticSecrets.githubToken();
    private static final String EMPLOYERS_PROJECT_AND_EDI = """
            projects:
              - name: service
                validation: edi
                tracker: { kind: jira, projectKey: SVC }
                forge: { kind: gitlab, host: forge.example.org, path: team/service, account: keeper }
                base: main
              - name: EDI
                validation: edi
                tracker: { kind: edi, projectKey: EDI }
                forge: { kind: github, path: example-owner/EDI, account: example-owner }
                base: main
            """;
    private static final String PROJECTS_NAMING_THEIR_LISTS = EMPLOYERS_PROJECT_AND_EDI
            .replace("SVC }\n", "SVC }\n    denyLists: [public-jobs, crew]\n")
            .replace("projectKey: EDI }\n", "projectKey: EDI }\n    denyLists: [public-names, crew]\n");
    private static final String EMPLOYERS_NAMES = """
            forge.example.org
            keeper
            tracker.example.org
            tracker-keys.yml
            deckhand
            """;
    private static final String NOTES_NAMING_THE_EMPLOYERS_OWN_NAMES = """
            Clone https://forge.example.org/team/service as keeper.
            Tickets live on https://tracker.example.org/browse/SVC-7.
            The access token sits in tracker-keys.yml.
            """;

    @TempDir
    private Path directory;

    @Nested
    @DisplayName("I-37 Machine differences come from the profile and the registry")
    class OneCodebasePerMachineChoices {

        @Test
        @DisplayName("AT-37 the full test suite runs green under both the laptop and desktop fixture profiles")
        void theSuitePassesUnderBothProfiles() throws IOException {
            assertThat(System.getProperty(MachineFixture.PROPERTY)).as("the profile this run of the suite is under").isIn("laptop", "desktop");
            TestHome home = TestHome.in(directory);
            assertThat(Files.readString(home.home().machineProfile())).isEqualTo(MachineFixture.current().profile());
        }

        @Test
        @DisplayName("AT-37 the two fixture profiles differ in the tracker, the ledger, the worked line and the Claude logins, and nothing else decides by machine")
        void theProfilesDifferOnlyInWhatTheMachineHolds() throws IOException {
            TestHome laptop = TestHome.in(directory.resolve("laptop")).on(MachineFixture.LAPTOP);
            TestHome desktop = TestHome.in(directory.resolve("desktop")).on(MachineFixture.DESKTOP);

            assertThat(laptop.machineProfile().tracker().kind()).isEqualTo(TrackerKind.JIRA);
            assertThat(laptop.machineProfile().time()).isEqualTo(new TimeSettings(true, true));
            assertThat(desktop.machineProfile().tracker().kind()).isEqualTo(TrackerKind.NONE);
            assertThat(desktop.machineProfile().time()).isEqualTo(new TimeSettings(false, false));
            assertThat(laptop.machineProfile().claudeLogins().names(new LoginName("side"))).isTrue();
            assertThat(desktop.machineProfile().claudeLogins().names(new LoginName("side"))).isFalse();
            assertThat(laptop.machineProfile().workers()).isEqualTo(desktop.machineProfile().workers());
        }
    }

    @Nested
    @DisplayName("I-38 Nothing secret or personal is ever published")
    class NothingPersonalIsPublished {

        @RegisterExtension
        private final TestProcesses processes = new TestProcesses();

        @ParameterizedTest(name = "{0}")
        @EnumSource(Leak.class)
        @DisplayName("AT-38 fixture branches with a secret, a deny-listed term or a personal path are refused at edi deliver and at the worker's push")
        @Tag("adapter")
        void deliveryAndPushRefuseEachKindOfLeak(Leak leak) throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeWithTheDenyList(directory);
            commitWork(home, leak.task(), leak);
            RunningHook push = pushStartedFor(home, leak.task(), processes);

            assertThatThrownBy(() -> home.deliverDraft().deliver(TaskReference.parse(leak.task()), Actor.PRIMARY))
                    .isInstanceOf(Refusal.class).hasMessageContaining("The publish check refuses").hasMessageNotContaining(TOKEN);
            HookRun refused = push.finished();
            assertThat(refused.refused()).isTrue();
            assertThat(refused.output()).contains("Refused: the outgoing commits carry a secret, personal material, a -SNAPSHOT version, an overlong commit subject or internal vocabulary.")
                    .doesNotContain(TOKEN).doesNotContain(DENIED_HOST);
            assertThat(home.forge().openedDrafts()).isEmpty();
        }

        @Test
        @DisplayName("AT-38 a fixture branch without a secret or personal material passes edi deliver and the worker's push")
        @Tag("adapter")
        void deliveryAndPushPassAClearBranch() throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeWithTheDenyList(directory);
            commitWork(home, "no-leak", copy -> copy.write("lamp.txt", "brass\n"));
            RunningHook push = pushStartedFor(home, "no-leak", processes);

            assertThat(home.deliverDraft().deliver(TaskReference.parse("no-leak"), Actor.PRIMARY).opened()).isTrue();
            HookRun passed = push.finished();
            assertThat(passed.refused()).as(passed.output()).isFalse();
            assertThat(home.forge().openedDrafts()).singleElement().satisfies(draft -> assertThat(draft.title()).isEqualTo("HRN-3 Work on no-leak"));
        }

        @Test
        @DisplayName("AT-38 an employer's project may push its own forge host, account, tracker host and keys file")
        @Tag("adapter")
        void aProjectMayPublishItsOwnNames() throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeOfAnEmployersProjectAndEdi(directory);

            HookRun push = pushOfNotes(home, "service", "SVC-7", NOTES_NAMING_THE_EMPLOYERS_OWN_NAMES, processes);

            assertThat(push.refused()).as(push.output()).isFalse();
        }

        @Test
        @DisplayName("AT-38 EDI's own push is refused the employer's forge host, account, tracker host and keys file")
        @Tag("adapter")
        void edisPushMayNotPublishTheEmployersNames() throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeOfAnEmployersProjectAndEdi(directory);

            HookRun push = pushOfNotes(home, "EDI", "EDI-7", NOTES_NAMING_THE_EMPLOYERS_OWN_NAMES, processes);

            assertThat(push.refused()).isTrue();
            assertThat(push.output()).contains("deny-list entry 1", "deny-list entry 2", "deny-list entry 3", "deny-list entry 4")
                    .doesNotContain("deny-list entry 5", "forge.example.org", "keeper", "tracker.example.org", "tracker-keys.yml");
        }

        @Test
        @DisplayName("AT-38 an employer's project is still refused another account's name beside its own names")
        @Tag("adapter")
        void anotherAccountIsStillRefused() throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeOfAnEmployersProjectAndEdi(directory);

            HookRun push = pushOfNotes(home, "service", "SVC-8", NOTES_NAMING_THE_EMPLOYERS_OWN_NAMES + "Ask deckhand for the review.\n", processes);

            assertThat(push.refused()).isTrue();
            assertThat(push.output()).contains("docs/notes.md:4 in commit").contains("deny-list entry 5")
                    .doesNotContain("deny-list entry 1", "deny-list entry 2", "deny-list entry 3", "deny-list entry 4", "deckhand");
        }

        @Test
        @DisplayName("AT-38 the publish check in an employer's project clone clears its own forge host, account, tracker host and keys file")
        @Tag("adapter")
        void aProjectsCloneMayPublishItsOwnNames() throws IOException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeOfAnEmployersProjectAndEdi(directory);

            PublishVerdict verdict = publishCheckOfNotesIn(home, "service", "SVC-10", NOTES_NAMING_THE_EMPLOYERS_OWN_NAMES);

            assertThat(verdict.findings()).isEmpty();
        }

        @Test
        @DisplayName("AT-38 the publish check in EDI's clone refuses the employer's forge host, account, tracker host and keys file")
        @Tag("adapter")
        void edisCloneMayNotPublishTheEmployersNames() throws IOException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeOfAnEmployersProjectAndEdi(directory);

            PublishVerdict verdict = publishCheckOfNotesIn(home, "EDI", "EDI-10", NOTES_NAMING_THE_EMPLOYERS_OWN_NAMES);

            assertThat(verdict.allowsPush()).isFalse();
            assertThat(verdict.findings().toString()).contains("deny-list entry 1", "deny-list entry 2", "deny-list entry 3", "deny-list entry 4")
                    .doesNotContain("deny-list entry 5", "forge.example.org", "keeper", "tracker.example.org", "tracker-keys.yml");
        }

        @Test
        @DisplayName("AT-38 a push is refused a term of a list its project names, by the list and the entry's number, and passes a term only another project's list holds")
        @Tag("adapter")
        void eachProjectIsCheckedAgainstTheListsItNames() throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeWhoseProjectsNameTheirLists(directory);
            String notes = "The breakwater lamp.\nThe tide-table job.\n";

            HookRun service = pushOfNotes(home, "service", "SVC-7", notes, processes);
            HookRun edi = pushOfNotes(home, "EDI", "EDI-7", notes, processes);

            assertThat(service.refused()).isTrue();
            assertThat(service.output()).contains("docs/notes.md:2 in commit").contains("deny-list public-jobs entry 1")
                    .doesNotContain("public-names", "docs/notes.md:1 in commit", "tide-table", "breakwater");
            assertThat(edi.refused()).isTrue();
            assertThat(edi.output()).contains("docs/notes.md:1 in commit").contains("deny-list public-names entry 2")
                    .doesNotContain("public-jobs", "docs/notes.md:2 in commit", "tide-table", "breakwater");
        }

        @Test
        @DisplayName("AT-38 a list two projects name and the machine-wide list are checked for both, and only the machine-wide list spares a project's own names")
        @Tag("adapter")
        void aSharedListAndTheMachineWideListAreCheckedForEveryProjectNamingThem() throws IOException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeWhoseProjectsNameTheirLists(directory);
            String notes = "Ask deckhand and keeper.\nThe boatswain signs.\n";

            assertThat(publishCheckOfNotesIn(home, "service", "SVC-10", notes).findings()).extracting(PublishFinding::reason)
                    .containsExactly("deny-list entry 5", "deny-list crew entry 1");
            assertThat(publishCheckOfNotesIn(home, "EDI", "EDI-10", notes).findings()).extracting(PublishFinding::reason)
                    .containsExactly("deny-list entry 2", "deny-list entry 5", "deny-list crew entry 1");
        }

        @Test
        @DisplayName("AT-38 a path that carries a term of a list its project names is named by its position")
        @Tag("adapter")
        void aPathCarryingATermOfANamedListIsNamedByItsPosition() throws IOException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeWhoseProjectsNameTheirLists(directory);
            FixtureRepository clone = FixtureRepository.at(home.registry().entryOf(new ProjectName("EDI")).projectClone());
            clone.write("docs/breakwater.md", "A lamp.\n").commit("EDI-11 Describe the lamp");

            PublishVerdict verdict = home.publishCheck().check(clone.root(), new RevisionRange("HEAD~1..HEAD"));

            assertThat(verdict.findings()).singleElement().satisfies(finding -> assertThat(finding)
                    .hasToString("path 1 of commit " + clone.head().substring(0, 7) + ": deny-list public-names entry 2"));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(UnfilledList.class)
        @DisplayName("AT-38 a list a project names that is missing or holds no term refuses the worker's push and edi deliver, naming the list, and edi health says so")
        @Tag("adapter")
        void anUnfilledListIsNeverPassedInSilence(UnfilledList unfilled) throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            WorkerFixtures.harnessWith(home, "denyLists: [public-names]");
            unfilled.into(home);
            commitWork(home, "fit-lamp", copy -> copy.write("lamp.txt", "brass\n"));
            RunningHook push = pushStartedFor(home, "fit-lamp", processes);
            String refusal = "The deny-list public-names, which harness names in the project registry, is missing or holds no term, so nothing of harness"
                    + " is published; write its terms, one per line, in config/publish-denylists/public-names in the EDI home.";

            assertThatThrownBy(() -> home.deliverDraft().deliver(TaskReference.parse("fit-lamp"), Actor.PRIMARY))
                    .isInstanceOf(Refusal.class).hasMessage(refusal);
            HookRun refused = push.finished();
            assertThat(refused.refused()).isTrue();
            assertThat(refused.output()).contains(refusal);
            assertThat(home.forge().openedDrafts()).isEmpty();
            assertThat(home.checkedTerms().current().projects()).filteredOn(project -> project.project().value().equals("harness"))
                    .singleElement().satisfies(project -> assertThat(project.refusal()).isEqualTo(refusal));
        }

        @Test
        @DisplayName("AT-38 a list that cannot be read refuses the check, naming the list, and edi health still counts the other projects' terms")
        void anUnreadableListIsRefusedByItsNameAndLeavesTheOtherProjectsCounted() throws IOException {
            TestHome home = homeWhoseProjectsNameTheirLists(directory);
            Files.write(home.home().publishDenyList(new DenyListName("public-jobs")), "mar\u00e9e\n".getBytes(StandardCharsets.ISO_8859_1));

            assertThat(home.checkedTerms().current().projects()).containsExactly(
                    new CheckedProject(new ProjectName("service"), 0, "The deny-list config/publish-denylists/public-jobs in the EDI home cannot be read,"
                            + " so nothing it guards is published; make it a readable text file in UTF-8."),
                    new CheckedProject(new ProjectName("EDI"), 8, null));
        }

        @Test
        @DisplayName("AT-38 edi health counts the terms each project's pushes are checked against, its own names spared")
        void healthCountsTheTermsOfEachProject() throws IOException {
            TestHome home = homeWhoseProjectsNameTheirLists(directory);

            assertThat(home.checkedTerms().current().projects()).containsExactly(
                    new CheckedProject(new ProjectName("service"), 3, null),
                    new CheckedProject(new ProjectName("EDI"), 8, null));
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"service, SVC-9", "EDI, EDI-9"})
        @DisplayName("AT-38 a secret is still refused from an employer's project and from EDI alike")
        @Tag("adapter")
        void aSecretIsStillRefusedFromEitherProject(String project, String key) throws IOException, InterruptedException {
            assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
            TestHome home = homeOfAnEmployersProjectAndEdi(directory);
            String token = SyntheticSecrets.githubToken();

            HookRun push = pushOfNotes(home, project, key, "forge.token=" + token + "\n", processes);

            assertThat(push.refused()).isTrue();
            assertThat(push.output()).contains("docs/notes.md:1 in commit").doesNotContain("deny-list entry").doesNotContain(token);
        }

        @Test
        @DisplayName("AT-38 the captain's personality and own exchanges reach no brief, steer, status, board or decision card, only the primary's own words")
        @Tag("adapter")
        void thePersonalityStaysBetweenTheCaptainAndThePrimary() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory).writing("config/personal.yaml", CAPTAINS_VOICE);
            Worker lamp = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3"), CategoryId.IMPLEMENTATION);
            Worker scout = WorkerFixtures.servingWorkerOn(home, WorkerFixtures.queued("survey-lamps", TaskKind.SCOUT, "harness", "HRN-4"), CategoryId.RESEARCH);
            WorkerBriefs briefs = new WorkerBriefs();
            String primarysOwnWords = new PersonalityText().text(home.personalityQuery().current());

            home.steerWorker().steer(TaskReference.parse("fit-lamp"), "Use the brass screws.", null, Actor.PRIMARY);
            home.recordStatus().report(lamp.id(), StatusState.WORKING, null, null, "Fitting the brass lamp.");
            home.storing(List.of(WorkerFixtures.queued("choose-lamp", TaskKind.CAPTAIN, "harness", null)));
            home.raiseDecision().raise(new TaskReference.ById(new TaskId("choose-lamp")), Cards.card("Which lamp?"), Actor.PRIMARY);
            Path board = Files.writeString(Files.createDirectories(home.workersRoot().taskDirectory(scout.id().task())).resolve("board.html"), "<!doctype html>\n");
            home.boardHost().holdsTheNextPollOpen();
            home.armBoard().arm(scout.id(), TaskReference.parse("survey-lamps"), board, BoardRounds.asking(2));
            List<String> everythingAWorkerOrTheOutsideReads = Stream.of(
                    BriefFixtures.everyKindOfBrief().map(briefs::briefFor),
                    BriefFixtures.everyKindOfBrief().map(facts -> briefs.pipelineIntentFor(facts).text()),
                    home.inbox().allOf(lamp.id().task()).stream().flatMap(message -> Stream.of(message.body(), message.notice())),
                    Stream.of(captainReportOf(home))).flatMap(texts -> texts).toList();

            assertThat(primarysOwnWords).contains(CANARY_ADDRESS);
            assertThat(home.exampleQuery().examples().inOrderKept()).singleElement()
                    .satisfies(example -> assertThat(example.said()).isEqualTo(CANARY_LINE));
            assertThat(everythingAWorkerOrTheOutsideReads).isNotEmpty().allSatisfy(text -> assertThat(text)
                    .doesNotContain(CANARY_ADDRESS, CANARY_LINE, CANARY_FIT)
                    .doesNotContain(Stream.of(Scale.values()).flatMap(TwoMachinesTest::eachLevelInWords).toArray(String[]::new)));
        }
    }

    @Nested
    @DisplayName("I-39 Publication targets are declared, never inferred")
    class PublicationTargetsAreDeclared {

        @RegisterExtension
        private final TestProcesses processes = new TestProcesses();

        @Test
        @DisplayName("AT-43 a push from a copy to another repository is refused, and edi push and edi deliver refuse a clone whose origin points at one")
        @Tag("adapter")
        void aChangedOriginIsRefused() throws IOException, InterruptedException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            FixtureRepository copy = publishedCopy(home, "fit-lamp", "HRN-3");
            copy.write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
            String elsewhere = "https://someone:" + SyntheticSecrets.githubToken() + "@github.com/someone-else/harness.git";
            cloneOfTheHarness(home).run("remote", "set-url", "--push", "origin", elsewhere);
            home.forge().pushed(BranchName.parse("feature/HRN-3"), copy.head());

            Stream.<ThrowingCallable>of(() -> home.deliverDraft().deliver(TaskReference.parse("fit-lamp"), Actor.PRIMARY),
                    () -> home.pushBranch().pushTheBranchOf(new TaskId("fit-lamp"))).forEach(publishing -> assertThatThrownBy(publishing)
                            .isInstanceOf(Refusal.class)
                            .hasMessage("This work is published only to https://github.com/example-owner/harness, the repository its project registers,"
                                    + " and the push goes to github.com/someone-else/harness."));
            HookRun push = PrePushHook.pushes(copy, home.home().root(), "feature/HRN-3", elsewhere, processes);
            assertThat(push.refused()).isTrue();
            assertThat(push.output()).contains("This work is published only to https://github.com/example-owner/harness")
                    .doesNotContain(elsewhere.substring(elsewhere.indexOf(':', 6) + 1, elsewhere.indexOf('@')));
            assertThat(home.forge().openedDrafts()).isEmpty();
            assertThat(home.deliveries().of(new TaskId("fit-lamp"))).isEmpty();
        }

        @Test
        @DisplayName("AT-43 EDI's own Publish refuses a project clone whose origin points at another repository and pushes nothing")
        @Tag("adapter")
        void aChangedOriginOfTheCloneIsRefusedAtPublish() throws IOException {
            TestHome home = WorkerFixtures.homeWithProjects(directory);
            home.buildingWith(new RecordingProjectBuild(home.clock()));
            WorkerFixtures.harnessWith(home, "quickChecks: ./mvnw -B -ntp test -Pfast").queueingValidationsByHand();
            Worker worker = WorkerFixtures.dispatchedShip(home, "fit-lamp", "HRN-3");
            FixtureRepository.at(home.workersRoot().copyOf(new ProjectName("harness"), new TaskId("fit-lamp")))
                    .write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
            FixtureRepository clone = FixtureRepository.at(home.registry().entryOf(new ProjectName("harness")).projectClone());
            clone.run("remote", "set-url", "--push", "origin", "https://github.com/someone-else/harness.git");
            Validation validation = home.startValidation().validateTheCopyOf(new TaskId("fit-lamp"), Actor.worker(worker.id()));
            home.verifyTheQueuedValidations();
            Reviewer reviewer = home.reviewerLaunches().launchTheNextInTurn().orElseThrow();
            home.reportReview().report(reviewer.validation(), "{\"findings\": []}");

            home.publishStage().publishTheValidatedHeads();

            Validation refused = home.validations().get(validation.id());
            assertThat(refused.outcome()).isEqualTo(ValidationOutcome.FAILED);
            assertThat(refused.publish().findings()).singleElement().satisfies(finding -> assertThat(finding.description())
                    .isEqualTo("Publish was refused: This work is published only to https://github.com/example-owner/harness,"
                            + " the repository its project registers, and the push goes to github.com/someone-else/harness."));
            assertThat(home.validations().publicationOf(validation.id())).hasValueSatisfying(publication -> assertThat(publication.head()).isEmpty());
            assertThat(home.forge().openedDrafts()).isEmpty();
            assertThat(home.deliveries().of(new TaskId("fit-lamp"))).isEmpty();
        }
    }

    private static Stream<String> eachLevelInWords(Scale scale) {
        return scale.description().levels().stream().map(level -> scale.word() + " - " + level.words());
    }

    private static String captainReportOf(TestHome home) {
        return PresenterFixtures.captainReportPresenter().text(new CaptainReport(home.fleetSnapshot().snapshot(), ReportWidth.standard(),
                Presence.presentSince(TestHome.START), null, null, null, null));
    }

    private static TestHome homeWithTheDenyList(Path directory) throws IOException {
        return WorkerFixtures.homeWithProjects(directory).writing("config/publish-denylist", DENIED_HOST + "\n");
    }

    private static void commitWork(TestHome home, String task, Work work) throws IOException {
        FixtureRepository copy = publishedCopy(home, task, "HRN-3");
        work.into(copy);
        copy.commit("HRN-3 Add the work");
        home.forge().pushed(BranchName.parse(branchOf(home, task)), copy.head());
    }

    private static FixtureRepository publishedCopy(TestHome home, String task, String key) throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip(task, "harness", key)));
        DispatchOutcome dispatched = home.dispatchTask().dispatch(TaskReference.parse(task),
                new DispatchRequest(CategoryId.IMPLEMENTATION, "", List.of(), null), CallingSession.UNNAMED, Actor.PRIMARY);
        FixtureRepository copy = FixtureRepository.at(dispatched.launched().worktree());
        cloneOfTheHarness(home).run("remote", "set-url", "--push", "origin", REGISTERED);
        return copy;
    }

    private static FixtureRepository cloneOfTheHarness(TestHome home) {
        return FixtureRepository.at(home.registry().entryOf(new ProjectName("harness")).projectClone());
    }

    private static String branchOf(TestHome home, String task) {
        return home.dispatches().of(new TaskId(task)).orElseThrow().branch().toString();
    }

    private static RunningHook pushStartedFor(TestHome home, String task, TestProcesses processes) throws IOException {
        return PrePushHook.starts(copyOf(home, task), home.home().root(), branchOf(home, task), REGISTERED, processes);
    }

    private static FixtureRepository copyOf(TestHome home, String task) {
        return FixtureRepository.at(home.workersRoot().copyOf(new ProjectName("harness"), new TaskId(task)));
    }

    private static TestHome homeOfAnEmployersProjectAndEdi(Path directory) throws IOException {
        TestHome home = TestHome.in(directory.resolve("home")).on(MachineFixture.LAPTOP)
                .registering(EMPLOYERS_PROJECT_AND_EDI)
                .writing("config/publish-denylist", EMPLOYERS_NAMES);
        WorkerFixtures.cloneOf(directory, home, "service");
        WorkerFixtures.cloneOf(directory, home, "EDI");
        return home;
    }

    private static TestHome homeWhoseProjectsNameTheirLists(Path directory) throws IOException {
        return homeOfAnEmployersProjectAndEdi(directory).registering(PROJECTS_NAMING_THEIR_LISTS)
                .writing("config/publish-denylists/public-jobs", "tide-table\n")
                .writing("config/publish-denylists/public-names", "# the harbour\nbreakwater\nlighthouse\n")
                .writing("config/publish-denylists/crew", "boatswain\n");
    }

    private static HookRun pushOfNotes(TestHome home, String project, String key, String notes, TestProcesses processes)
            throws IOException, InterruptedException {
        ProjectEntry entry = home.registry().entryOf(new ProjectName(project));
        FixtureRepository copy = copyWithItsHooks(home, entry, BranchName.parse("feature/" + key));
        copy.write("docs/notes.md", notes).commit(key + " Write the notes");
        return PrePushHook.pushes(copy, home.home().root(), "feature/" + key, entry.requireForge().repository().url() + ".git", processes);
    }

    private static FixtureRepository copyWithItsHooks(TestHome home, ProjectEntry project, BranchName branch) throws IOException {
        TaskId task = new TaskId(branch.workKey().toString().toLowerCase(Locale.ROOT));
        return FixtureRepository.at(home.isolatedCopies().prepare(project, task, branch, project.requireBase()));
    }

    private static PublishVerdict publishCheckOfNotesIn(TestHome home, String project, String key, String notes) throws IOException {
        Path clone = home.registry().entryOf(new ProjectName(project)).projectClone();
        FixtureRepository.at(clone).write("docs/notes.md", notes).commit(key + " Write the notes");
        return home.publishCheck().check(clone, new RevisionRange("HEAD~1..HEAD"));
    }

    @FunctionalInterface
    private interface Work {

        void into(FixtureRepository copy) throws IOException;
    }

    private enum UnfilledList {

        MISSING {
            @Override
            void into(TestHome home) {
                assertThat(home.home().publishDenyList(new DenyListName("public-names"))).doesNotExist();
            }
        },
        HOLDING_ONLY_A_COMMENT {
            @Override
            void into(TestHome home) throws IOException {
                home.writing("config/publish-denylists/public-names", "# to be filled\n\n");
            }
        };

        abstract void into(TestHome home) throws IOException;
    }

    private enum Leak implements Work {

        SECRET("leak-secret") {
            @Override
            public void into(FixtureRepository copy) throws IOException {
                copy.write("config/app.properties", "forge.token=" + TOKEN + "\n");
            }
        },
        DENY_LISTED_TERM("leak-term") {
            @Override
            public void into(FixtureRepository copy) throws IOException {
                copy.write("docs/mirror.md", "Clone from https://git." + DENIED_HOST + "/team/harness\n");
            }
        },
        PERSONAL_PATH("leak-path") {
            @Override
            public void into(FixtureRepository copy) throws IOException {
                copy.write("personal/notes.md", "my own notes\n").forceAdd("personal/notes.md");
            }
        };

        private final String task;

        Leak(String task) {
            this.task = task;
        }

        String task() {
            return task;
        }
    }
}
