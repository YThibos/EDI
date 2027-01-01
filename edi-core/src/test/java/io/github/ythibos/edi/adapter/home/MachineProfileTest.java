package io.github.ythibos.edi.adapter.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.application.port.WorkerRuntime.Login;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.WalkThroughLimit;
import io.github.ythibos.edi.domain.exchange.InstanceName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.speech.SpeechDevice;
import io.github.ythibos.edi.domain.speech.SpeechMachine;
import io.github.ythibos.edi.domain.speech.SpeechPlayer;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.PermissionMode;
import io.github.ythibos.edi.domain.worker.WorkerAccount;
import io.github.ythibos.edi.testing.ExampleHome;

@Tag("adapter")
class MachineProfileTest {

    private static final CarriedMachineSettings NOTHING_CARRIED = new CarriedMachineSettings(null, null, null, null);

    @TempDir
    private Path home;

    @Test
    void readsTheWorkerSettingsOfTheExampleProfile() throws IOException {
        WorkerSettings workers = profileOf(ExampleHome.file("config/machine.yaml")).workers();

        assertThat(workers.models().strongestFirst()).hasSize(3);
        assertThat(workers.disallowedTools()).isEmpty();
        assertThat(workers.permissionMode()).isEqualTo(PermissionMode.BYPASS);
    }

    @Test
    void allowsNoModelWithoutAProfileAndRefusesAMalformedToolList() throws IOException {
        assertThat(new MachineProfile(new EdiHome(home)).workers().models().strongestFirst()).isEmpty();

        for (String malformed : List.of("\"Web Search\"", "\"Bash(git push\"", "\"Bash(x)(y)\"", "\"\"")) {
            MachineProfile profile = profileOf("workers:\n  disallowedTools: [WebFetch, " + malformed + "]\n");
            assertThatThrownBy(profile::workers).isInstanceOf(InvalidConfiguration.class).hasMessageContaining("is not a tool name");
        }
        assertThat(profileOf("workers:\n  disallowedTools: [WebFetch, \"Bash(git push:*)\", mcp__forge__merge]\n  permissionMode: auto\n").workers())
                .extracting(WorkerSettings::permissionMode).isEqualTo(PermissionMode.AUTO);
        assertThatThrownBy(() -> profileOf("workers:\n  permissionMode: yolo\n").workers()).hasMessageContaining("bypass, auto or prompt");
    }

    @Test
    void namesNoWorkerAccountWithoutAUserUnderWorkers() throws IOException {
        assertThat(new MachineProfile(new EdiHome(home.resolve("elsewhere"))).workerAccount()).isEmpty();
        assertThat(profileOf("workers:\n  permissionMode: auto\n").workerAccount()).isEmpty();
    }

    @Test
    void namesTheWorkerAccountOfTheUserUnderWorkers() throws IOException {
        assertThat(profileOf("workers:\n  user: robot\n").workerAccount()).contains(new WorkerAccount("robot"));
        assertThat(profileOf(ExampleHome.file("config/machine.yaml")).workerAccount()).contains(new WorkerAccount("edi-worker"));
    }

    @Test
    void refusesAWorkerUserThatIsNoAccountName() throws IOException {
        for (String malformed : List.of("workers:\n  user: Edi Worker\n", "workers:\n  user: \"\"\n", "workers:\n  user: 1worker\n")) {
            assertThatThrownBy(profileOf(malformed)::workerAccount).isInstanceOf(InvalidConfiguration.class).hasMessageContaining("is not an account name");
        }
    }

    @Test
    void holdsTenLooksInAWalkThroughUnlessTheProfileSaysOtherwise() throws IOException {
        assertThat(profileOf("machine: example\n").walkThroughLimit()).isEqualTo(new WalkThroughLimit(10));
        assertThat(profileOf("walkThrough: {}\n").walkThroughLimit()).isEqualTo(new WalkThroughLimit(10));
        assertThat(profileOf(ExampleHome.file("config/machine.yaml")).walkThroughLimit()).isEqualTo(new WalkThroughLimit(10));
        assertThat(profileOf("walkThrough:\n  mostStops: 14\n").walkThroughLimit()).isEqualTo(new WalkThroughLimit(14));
        assertThatThrownBy(profileOf("walkThrough:\n  mostStops: 0\n")::walkThroughLimit).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("walkThrough.mostStops is 0");
    }

    @Test
    void namesNoExchangeWithoutItsSection() throws IOException {
        assertThat(profileOf("machine: example\n").exchange()).isEmpty();
    }

    @Test
    void namesTheExchangesCloneAndOwnBranchAndChecksItEveryFiveMinutesUnlessTheProfileSaysOtherwise() throws IOException {
        assertThat(profileOf("exchange:\n  clone: /srv/instances\n  ownBranch: desktop\n").exchange())
                .contains(new ExchangeSetup(Path.of("/srv/instances"), new InstanceName("desktop"), Duration.ofMinutes(5)));
        assertThat(profileOf("exchange:\n  clone: ~/instances\n  ownBranch: laptop\n  checkEvery: PT1M\n").exchange())
                .contains(new ExchangeSetup(Path.of(System.getProperty("user.home"), "instances"), new InstanceName("laptop"), Duration.ofMinutes(1)));
    }

    @Test
    void refusesAnExchangeSectionThatLacksItsCloneOrOwnBranchOrHoldsNoDuration() throws IOException {
        assertThatThrownBy(profileOf("exchange:\n  ownBranch: desktop\n")::exchange).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("exchange names no clone");
        assertThatThrownBy(profileOf("exchange:\n  clone: /srv/instances\n")::exchange).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("exchange names no ownBranch");
        assertThatThrownBy(profileOf("exchange:\n  clone: instances\n  ownBranch: desktop\n")::exchange).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("neither an absolute path nor one under ~/");
        assertThatThrownBy(profileOf("exchange:\n  clone: /srv/instances\n  ownBranch: desktop\n  checkEvery: often\n")::exchange)
                .isInstanceOf(InvalidConfiguration.class).hasMessageContaining("not a duration such as PT5M");
    }

    @Test
    void masksTheCredentialsOfAnAddressWrittenInPlaceOfASection() throws IOException {
        for (String address : List.of("http://jdoe:s3cret@proxy.example.org:3128", "jdoe:s3cret@proxy.example.org:3128", "\"http://jdoe:s3c ret@proxy.example.org:3128\"")) {
            assertThatThrownBy(profileOf("exchange: " + address + "\n")::exchange).isInstanceOf(InvalidConfiguration.class)
                    .hasMessageContaining("***@proxy.example.org:3128").hasMessageNotContainingAny("jdoe", "s3c", "ret@");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "exchange:\n  clone: \"http://jdoe:s3cret@proxy.example.org:3128\n",
        "exchange:\n  clone: \"http://jdoe:s3cret-s3cret-s3cret-s3cret-s3cret-s3cret@proxy.example.org:3128\n",
        "exchange:\n  clone: \"http://jdoe:s3cret-s3cret-s3cret-s3cret-s3cret-s3cret-s3cret\\q@proxy.example.org:3128\"\n",
        "exchange:\n  clone: 'http://jdoe:s3'cret@proxy.example.org:3128'\n"})
    void saysWhereAProfileIsMalformedWithoutQuotingTheAddressOnThatLine(String malformed) throws IOException {
        MachineProfile profile = profileOf(malformed);

        for (ThrowingCallable reading : List.<ThrowingCallable>of(profile::exchange, () -> profile.contentWith(NOTHING_CARRIED))) {
            assertThatThrownBy(reading).isInstanceOf(InvalidConfiguration.class)
                    .hasMessageContaining("line 2, column ").hasMessageNotContainingAny("jdoe", "s3", "cret");
        }
    }

    @Test
    void readsTheTrackerAndTimeOfTheExampleProfile() throws IOException {
        MachineProfile profile = profileOf(ExampleHome.file("config/machine.yaml"));

        TrackerSettings tracker = profile.tracker();
        assertThat(tracker.kind()).isEqualTo(TrackerKind.JIRA);
        assertThat(tracker.baseUrl()).hasToString("https://jira.example.org");
        assertThat(tracker.credentials()).isEqualTo(new TrackerSettings.Credentials(Path.of("/path/to/tracker-keys.yml"), "JIRA"));
        assertThat(tracker.evergreen()).containsExactlyInAnyOrder(WorkKey.parse("EXAMPLE-1"), WorkKey.parse("EXAMPLE-2"));
        assertThat(tracker.evergreenTicket("tooling")).contains(WorkKey.parse("EXAMPLE-2"));
        assertThat(tracker.evergreenTicket("travel")).isEmpty();
        assertThat(tracker.toolingTicket()).contains(WorkKey.parse("EXAMPLE-2"));
        assertThat(tracker.requireWorkingStatus()).isEqualTo("In Progress");
        assertThat(tracker.requireReadyForReviewStatus()).isEqualTo("In Review");
        assertThat(tracker.mergedStatus()).isEqualTo("In Test");
        assertThat(tracker.reviewStatuses()).containsExactly("In Review");
        assertThat(tracker.implementedStatuses()).containsExactly("In Test", "Done");
        assertThat(tracker.doneStatus()).isEqualTo("Done");
        assertThat(profile.time()).isEqualTo(new TimeSettings(true, true));
    }

    @Test
    void readsNoTrackerAndNoTimeWithoutThoseSections() throws IOException {
        MachineProfile desktop = profileOf("tracker:\n  kind: none\ntime:\n  fleetLedger: false\n");

        assertThat(desktop.tracker()).isEqualTo(TrackerSettings.none());
        assertThat(desktop.time()).isEqualTo(new TimeSettings(false, false));
        assertThat(new MachineProfile(new EdiHome(home.resolve("elsewhere"))).tracker().isJira()).isFalse();
    }

    @Test
    void refusesAJiraTrackerItCouldNotReachOrMoveSafely() throws IOException {
        String complete = """
                tracker:
                  kind: jira
                  baseUrl: https://jira.example.org
                  credentials: { keysFile: /keys.yml, section: JIRA }
                  workflow: [To Do, Done]
                  mergedStatus: Done
                  issueType: Story
                """;
        assertThat(profileOf(complete).tracker().isJira()).isTrue();

        for (String broken : List.of(complete.replace("https://jira", "http://jira"), complete.replace("  credentials: { keysFile: /keys.yml, section: JIRA }\n", ""),
                complete.replace("keysFile: /keys.yml", "keysFile: keys.yml"), complete.replace("mergedStatus: Done", "mergedStatus: Released"),
                complete.replace("  issueType: Story\n", ""), complete.replace("kind: jira", "kind: edi"),
                complete.replace("  issueType: Story\n", "  issueType: Story\n  reviewStatuses: [In Review]\n"),
                complete.replace("  issueType: Story\n", "  issueType: Story\n  implementedStatuses: [Shipped]\n"),
                complete.replace("  issueType: Story\n", "  issueType: Story\n  doneStatus: Shipped\n"),
                complete.replace("  issueType: Story\n", "  issueType: Story\n  workingStatus: Started\n"),
                complete.replace("  issueType: Story\n", "  issueType: Story\n  readyForReviewStatus: Reviewing\n"))) {
            MachineProfile profile = profileOf(broken);
            assertThatThrownBy(profile::tracker).isInstanceOf(InvalidConfiguration.class);
        }
    }

    @Test
    void refusesAMoveOrAWorklogTheJiraProfileNamesNoStatusOrTicketFor() throws IOException {
        TrackerSettings tracker = profileOf("""
                tracker:
                  kind: jira
                  baseUrl: https://jira.example.org
                  credentials: { keysFile: /keys.yml, section: JIRA }
                  workflow: [To Do, Done]
                  mergedStatus: Done
                  issueType: Story
                """).tracker();

        assertThatThrownBy(tracker::requireWorkingStatus).isInstanceOf(Refusal.class).hasMessageContaining("tracker.workingStatus");
        assertThatThrownBy(tracker::requireReadyForReviewStatus).isInstanceOf(Refusal.class).hasMessageContaining("tracker.readyForReviewStatus");
        assertThatThrownBy(tracker::requireToolingTicket).isInstanceOf(Refusal.class).hasMessageContaining("tracker.evergreen.tooling");
    }

    @Test
    void readsTheWindowsSideAndTheMemoryBudget() throws IOException {
        MachineProfile example = profileOf(ExampleHome.file("config/machine.yaml"));
        MachineProfile bare = new MachineProfile(new EdiHome(home.resolve("bare")));

        assertThat(example.windowsSide()).isEqualTo(new WindowsSide(true, true, Optional.empty()));
        assertThat(example.startupMemoryBudgetTokens()).isEqualTo(18_000);
        assertThat(bare.windowsSide()).isEqualTo(new WindowsSide(false, false, Optional.empty()));
        assertThat(bare.startupMemoryBudgetTokens()).isEqualTo(18_000);
        assertThat(profileOf("memory:\n  startupBudgetTokens: 9000\npresence:\n  calendar: none\n").windowsSide().outlookCalendar()).isFalse();
    }

    @Test
    void readsWhereWindowsPowerShellLies() throws IOException {
        String used = "notify:\n  windowsToast: true\n";

        assertThat(profileOf(used + "windows:\n  powershell: /opt/windows/powershell.exe\n").windowsSide().powershell())
                .contains(Path.of("/opt/windows/powershell.exe"));
        assertThat(profileOf(used + "windows:\n  powershell: ~/windows/powershell.exe\n").windowsSide().powershell())
                .contains(Path.of(System.getProperty("user.home"), "windows/powershell.exe"));
        assertThat(profileOf(used + "windows:\n  powershell: ' '\n").windowsSide().powershell()).isEmpty();
        assertThat(profileOf(used).windowsSide().powershell()).isEmpty();
    }

    @Test
    void opensTheSitrepAtSessionStartUnlessTheProfileSwitchesItOff() throws IOException {
        MachineProfile bare = new MachineProfile(new EdiHome(home.resolve("bare")));

        assertThat(bare.opensTheSitrepAtSessionStart()).isTrue();
        assertThat(profileOf(ExampleHome.file("config/machine.yaml")).opensTheSitrepAtSessionStart()).isTrue();
        assertThat(profileOf("console:\n  openSitrepAtSessionStart: false\n").opensTheSitrepAtSessionStart()).isFalse();
    }

    @Test
    void namesTheWslDistributionOnlyWhenTheConsoleSectionNamesOne() throws IOException {
        assertThat(new MachineProfile(new EdiHome(home.resolve("bare"))).wslDistribution()).isEmpty();
        assertThat(profileOf(ExampleHome.file("config/machine.yaml")).wslDistribution()).isEmpty();
        assertThat(profileOf("console:\n  wslDistribution: \"  \"\n").wslDistribution()).isEmpty();
        assertThat(profileOf("console:\n  wslDistribution: \" Lantern OS \"\n").wslDistribution()).hasValue("Lantern OS");
    }

    @Test
    void speaksOnTheProcessorUnlessTheSpeechSectionNamesTheGraphicsCard() throws IOException {
        assertThat(new MachineProfile(new EdiHome(home.resolve("bare"))).speechDevice()).isEqualTo(SpeechDevice.CPU);
        assertThat(profileOf(ExampleHome.file("config/machine.yaml")).speechDevice()).isEqualTo(SpeechDevice.CPU);
        assertThat(profileOf("speech:\n  engine: kokoro\n").speechDevice()).isEqualTo(SpeechDevice.CPU);
        assertThat(profileOf("speech:\n  device: cuda\n").speechDevice()).isEqualTo(SpeechDevice.CUDA);
        assertThat(profileOf("speech: { device: cpu }\n").speechDevice()).isEqualTo(SpeechDevice.CPU);
    }

    @Test
    void refusesASpeechDeviceSpeechDoesNotRunOn() throws IOException {
        assertThatThrownBy(profileOf("speech:\n  device: gpu\n")::speechDevice).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("speech.device holds \"gpu\", which is not a device speech runs on: cpu or cuda.");
    }

    @Test
    void runsSpeechAsTheSpeechSectionSaysAndAsUsualOnItsDeviceOtherwise() throws IOException {
        assertThat(profileOf(ExampleHome.file("config/machine.yaml")).speechMachine()).isEqualTo(SpeechMachine.usualOn(SpeechDevice.CPU));
        assertThat(profileOf("speech:\n  device: cuda\n").speechMachine()).isEqualTo(SpeechMachine.usualOn(SpeechDevice.CUDA));
        assertThat(profileOf("speech:\n  device: cpu\n  threads: 2\n  priority: 10\n  staleAfter: PT20S\n  player: windows\n").speechMachine())
                .isEqualTo(new SpeechMachine(SpeechDevice.CPU, 2, 10, Duration.ofSeconds(20), SpeechPlayer.WINDOWS));
    }

    @Test
    void refusesSpeechSettingsSpeechCannotRunWith() throws IOException {
        assertThatThrownBy(profileOf("speech:\n  staleAfter: soon\n")::speechMachine).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("speech.staleAfter holds \"soon\", which is not a duration such as PT10S.");
        assertThatThrownBy(profileOf("speech:\n  priority: 25\n")::speechMachine).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("speech.priority holds 25, which is not a nice level from 0 to 19.");
        assertThatThrownBy(profileOf("speech:\n  player: speakers\n")::speechMachine).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("speech.player holds \"speakers\"");
    }

    @Test
    void addsOnlyTheCarriedSettingsTheProfileLacks() throws IOException {
        CarriedMachineSettings carried = new CarriedMachineSettings(MachineProfile.workerRosterIn(ExampleHome.file("config/machine.yaml")), true, 18_000,
                Duration.ofHours(4));
        String partial = "machine: laptop\ntime:\n  fleetLedger: false\n";

        String added = profileOf(partial).contentWith(carried);
        Files.writeString(home.resolve("config/machine.yaml"), added);

        assertThat(profileOf(added).time().fleetLedger()).as("the profile's own setting").isFalse();
        assertThat(profileOf(added).startupMemoryBudgetTokens()).isEqualTo(18_000);
        assertThat(profileOf(added).supervision().pauseResurface()).isEqualTo(Duration.ofHours(4));
        assertThat(profileOf(added).workers().models().strongestFirst()).extracting(model -> model.id().value(), model -> model.takesEffort())
                .containsExactly(tuple("claude-opus-5-5", true), tuple("claude-sonnet-5-5", true), tuple("claude-haiku-5-5", false));
        assertThat(profileOf(added).name()).isEqualTo("laptop");
        assertThat(profileOf(added).contentWith(carried)).as("a profile that already holds every setting").isEqualTo(added);
        assertThat(new MachineProfile(new EdiHome(home.resolve("bare"))).contentWith(carried)).contains("fleetLedger: true", "startupBudgetTokens: 18000");
    }

    @Test
    void readsAnEditedProfileAtItsNextCallAndRefusesItWhileItIsMalformed() throws IOException {
        MachineProfile profile = profileOf("time:\n  fleetLedger: true\n");
        boolean before = profile.time().fleetLedger();

        Files.writeString(home.resolve("config/machine.yaml"), "time:\n  fleetLedger: false\n");
        boolean edited = profile.time().fleetLedger();
        Files.writeString(home.resolve("config/machine.yaml"), "time: [\n");

        assertThat(before).isTrue();
        assertThat(edited).isFalse();
        assertThatThrownBy(profile::time).isInstanceOf(InvalidConfiguration.class);
        assertThatThrownBy(profile::time).as("a malformed profile asked again").isInstanceOf(InvalidConfiguration.class);
    }

    @Test
    void readsHowOftenAnUnansweredWorkerQuestionIsRaisedAgainAndRefusesNone() throws IOException {
        Duration absent = profileOf("machine: laptop\n").supervision().questionReminder();
        Duration set = profileOf("supervision:\n  questionReminder: PT5M\n").supervision().questionReminder();
        MachineProfile never = profileOf("supervision:\n  questionReminder: PT0S\n");

        assertThat(absent).isEqualTo(Duration.ofMinutes(10));
        assertThat(set).isEqualTo(Duration.ofMinutes(5));
        assertThatThrownBy(never::supervision).isInstanceOf(InvalidConfiguration.class).hasMessageContaining("supervision.questionReminder");
    }

    @Test
    void readsAfterHowLongASilentReviewerIsEndedAndRefusesLessThanAMinute() throws IOException {
        assertThat(profileOf("machine: laptop\n").supervision().reviewerSilentAfter()).isEqualTo(Duration.ofMinutes(20));
        assertThat(profileOf("supervision:\n  reviewerSilentAfter: PT45M\n").supervision().reviewerSilentAfter()).isEqualTo(Duration.ofMinutes(45));
        MachineProfile atOnce = profileOf("supervision:\n  reviewerSilentAfter: PT30S\n");
        assertThatThrownBy(atOnce::supervision).isInstanceOf(InvalidConfiguration.class).hasMessageContaining("supervision.reviewerSilentAfter");
    }

    @Test
    void mapsEachClaudeLoginToItsConfigurationDirectoryAndKeepsTheDefaultInClaudeCodesOwnUnlessItIsNamed() throws IOException {
        ClaudeLogins example = profileOf(ExampleHome.file("config/machine.yaml")).claudeLogins();
        assertThat(example.named(new LoginName("hobby"))).isEqualTo(new Login(new LoginName("hobby"), Path.of(System.getProperty("user.home"), ".claude-hobby")));

        ClaudeLogins none = profileOf("machine: laptop\n").claudeLogins();
        assertThat(none.named(LoginName.DEFAULT).keepsClaudeCodesOwnDirectory()).isTrue();
        assertThat(none.names(new LoginName("hobby"))).isFalse();
        assertThatThrownBy(() -> none.named(new LoginName("hobby"))).hasMessageContaining("names no Claude login hobby under claude.logins");

        ClaudeLogins named = profileOf("claude:\n  logins:\n    default: { configDirectory: /logins/main }\n    hobby: { configDirectory: ~/.claude-hobby }\n")
                .claudeLogins();
        assertThat(named.named(LoginName.DEFAULT).configDirectory()).isEqualTo(Path.of("/logins/main"));
        assertThat(named.names(new LoginName("hobby"))).isTrue();
        assertThat(named.every()).containsExactlyInAnyOrder(new Login(LoginName.DEFAULT, Path.of("/logins/main")),
                new Login(new LoginName("hobby"), Path.of(System.getProperty("user.home"), ".claude-hobby")));
        assertThat(none.every()).containsExactly(new Login(LoginName.DEFAULT, null));
    }

    @Test
    void refusesALoginWithoutAnAbsoluteConfigurationDirectoryOrWithAMalformedName() throws IOException {
        assertThatThrownBy(profileOf("claude:\n  logins:\n    hobby: {}\n")::claudeLogins)
                .isInstanceOf(InvalidConfiguration.class).hasMessageContaining("claude.logins.hobby names no configDirectory");
        assertThatThrownBy(profileOf("claude:\n  logins:\n    hobby: { configDirectory: logins/hobby }\n")::claudeLogins).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("claude.logins.hobby.configDirectory is \"logins/hobby\", which is neither an absolute path nor one under ~/.");
        assertThatThrownBy(profileOf("claude:\n  logins:\n    Hobby Login: { configDirectory: /logins/hobby }\n")::claudeLogins)
                .isInstanceOf(InvalidConfiguration.class).hasMessageContaining("Hobby Login");
    }

    private MachineProfile profileOf(String yaml) throws IOException {
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/machine.yaml"), yaml);
        return new MachineProfile(new EdiHome(home));
    }
}
