package io.github.ythibos.edi.adapter.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.project.Project;
import io.github.ythibos.edi.domain.project.ProjectKey;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.publish.DenyListName;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.validation.ChecksRule;
import io.github.ythibos.edi.domain.worker.LoginName;

@Tag("adapter")
class ProjectRegistryTest {

    @TempDir
    private Path home;

    @Test
    void readsEachProjectWithItsWorkKeysAndLeavesTheRestToLaterReaders() throws IOException {
        register("""
                projects:
                  - name: harness
                    validation: edi
                    clone: ~/.edi/projects/harness
                    forge: { kind: github, path: someone/harness, account: someone }
                    tracker: { kind: edi, projectKey: HRN }
                    craftRules: true
                  - name: garden
                    validation: edi
                    delivery: local-branch
                """);

        assertThat(registry().projects()).containsExactly(
                new Project(new ProjectName("harness"), new ProjectKey("HRN")),
                new Project(new ProjectName("garden"), null));
    }

    @Test
    void readsTheStoryDirectoryAProjectKeepsItsStoriesIn() throws IOException {
        register("""
                projects:
                  - name: service
                    validation: edi
                    tracker: { kind: jira, projectKey: SVC }
                    storyDirectory: docs/stories/
                  - name: tool
                    validation: edi
                    storyDirectory: " "
                  - name: notes
                    validation: edi
                """);

        assertThat(registry().entryOf(new ProjectName("service")).stories()).contains("docs/stories");
        assertThat(registry().entryOf(new ProjectName("tool")).stories()).isEmpty();
        assertThat(registry().entryOf(new ProjectName("notes")).stories()).isEmpty();
    }

    @Test
    void registersNothingWithoutARegistry() throws IOException {
        assertThat(registry().projects()).isEmpty();

        register("  \n");

        assertThat(registry().projects()).isEmpty();
    }

    @Test
    void refusesARegistryItCannotRead() throws IOException {
        register("projects: [ unclosed");

        assertThatThrownBy(() -> registry().projects()).isInstanceOf(UnreadableRegistry.class).hasMessageContaining("projects.yaml cannot be read");
    }

    @Test
    void refusesAProjectNameEdiCannotUse() throws IOException {
        register("projects:\n  - name: two words\n    validation: edi\n");

        assertThatThrownBy(() -> registry().projects()).isInstanceOf(UnreadableRegistry.class).hasMessageContaining("two words");
    }

    @Test
    void readsTheForgeEachProjectIsBoundTo() throws IOException {
        register("""
                projects:
                  - name: service
                    validation: edi
                    forge: { kind: gitlab, host: forge.example.org, path: team/service, account: example-user }
                  - name: tool
                    validation: edi
                    forge: { kind: github, path: example-owner/tool, account: example-owner }
                  - name: notes
                    validation: edi
                    delivery: local-branch
                """);

        assertThat(registry().entryOf(new ProjectName("service")).forge())
                .isEqualTo(new RegisteredForge(new ForgeRepository(ForgeKind.GITLAB, "forge.example.org", "team/service"), "example-user"));
        assertThat(registry().entryOf(new ProjectName("tool")).forge().repository().url()).isEqualTo("https://github.com/example-owner/tool");
        assertThat(registry().entryOf(new ProjectName("notes")).forge()).isNull();
        assertThatThrownBy(() -> registry().entryOf(new ProjectName("notes")).requireForge())
                .isInstanceOf(Refusal.class).hasMessageContaining("notes registers no forge");
    }

    @Test
    void refusesAPerTaskDeliveryAsAProjectsDefaultAndAForgeWithoutItsAccount() throws IOException {
        register("projects:\n  - name: service\n    validation: edi\n    delivery: local-apply\n");
        assertThatThrownBy(() -> registry().entryOf(new ProjectName("service"))).isInstanceOf(UnreadableRegistry.class)
                .hasMessageContaining("never a project's default");

        register("projects:\n  - name: service\n    validation: edi\n    delivery: report\n");
        assertThatThrownBy(() -> registry().entryOf(new ProjectName("service"))).isInstanceOf(UnreadableRegistry.class)
                .hasMessageContaining("report is a delivery the captain asks for on one task, never a project's default");

        register("projects:\n  - name: service\n    validation: edi\n    forge: { kind: github, path: example-owner/service }\n");
        assertThatThrownBy(() -> registry().entryOf(new ProjectName("service"))).isInstanceOf(UnreadableRegistry.class)
                .hasMessageContaining("registered with the account every forge call for it runs under");
    }

    @Test
    void readsTheTrackerEachProjectBooksItsWorkOn() throws IOException {
        register("""
                projects:
                  - name: service
                    validation: edi
                    tracker: { kind: jira, projectKey: SVC }
                  - name: harness
                    validation: edi
                    tracker: { kind: edi, projectKey: HRN }
                  - name: notes
                    validation: edi
                    delivery: local-branch
                """);

        assertThat(registry().entryOf(new ProjectName("service")).tracker()).isEqualTo(TrackerKind.JIRA);
        assertThat(registry().entryOf(new ProjectName("harness")).tracker()).isEqualTo(TrackerKind.EDI);
        assertThat(registry().entryOf(new ProjectName("notes")).tracker()).isEqualTo(TrackerKind.NONE);

        register("projects:\n  - name: service\n    validation: edi\n    tracker: { projectKey: SVC }\n");
        assertThatThrownBy(() -> registry().entryOf(new ProjectName("service"))).isInstanceOf(UnreadableRegistry.class)
                .hasMessageContaining("A project's tracker names its kind: jira, edi, github or none.");
    }

    @Test
    void acceptsEdisValidationAndRefusesAnyOtherWithTheLineToChange() throws IOException {
        register("""
                projects:
                  - name: service
                    validation: edi
                  - name: harness
                    validation: shadow
                """);
        String refusal = "harness names validation: shadow in the project registry, and every project is validated by edi validate;"
                + " change that line to validation: edi.";

        assertThat(registry().entryOf(new ProjectName("service")).project().name()).isEqualTo(new ProjectName("service"));
        assertThatThrownBy(() -> registry().entries()).isInstanceOf(Refusal.class).hasMessage(refusal);
        assertThatThrownBy(() -> registry().requireEveryReadableProjectValidatedByEdi()).isInstanceOf(Refusal.class).hasMessage(refusal);
    }

    @Test
    void refusesAnEntryThatNamesNoValidationWithTheLineToAdd() throws IOException {
        register("""
                projects:
                  - name: service
                    validation: edi
                  - name: tool
                """);
        String refusal = "tool names no validation in the project registry, and every project is validated by edi validate;"
                + " add the line validation: edi to its entry.";

        assertThatThrownBy(() -> registry().entryOf(new ProjectName("tool"))).isInstanceOf(Refusal.class).hasMessage(refusal);
        assertThatThrownBy(() -> registry().entries()).isInstanceOf(Refusal.class).hasMessage(refusal);
        assertThatThrownBy(() -> registry().requireEveryReadableProjectValidatedByEdi()).isInstanceOf(Refusal.class).hasMessage(refusal);
    }

    @Test
    void readsTheLabelsAProjectReleasesByAndWhatASkippedPipelineCountsAs() throws IOException {
        register("""
                projects:
                  - name: service
                    validation: edi
                    skippedPipelinePasses: true
                    releaseLabels: { oneOf: [release::patch, release::minor], default: release::patch }
                  - name: harness
                    validation: edi
                """);

        assertThat(registry().entryOf(new ProjectName("service")).checksRule()).isEqualTo(new ChecksRule(true, true,
                Optional.of(new ReleaseLabels(List.of("release::patch", "release::minor"), "release::patch"))));
        assertThat(registry().entryOf(new ProjectName("harness")).checksRule()).isEqualTo(new ChecksRule(true, false, Optional.empty()));
    }

    @Test
    void refusesReleaseLabelsWithoutADefaultAmongThem() throws IOException {
        register("""
                projects:
                  - name: harness
                    validation: edi
                    releaseLabels: { oneOf: ['release::patch'] }
                """);

        assertThatThrownBy(() -> registry().entries()).hasMessageContaining("The default release label is one of [release::patch], not null");
    }

    @Test
    void givesTheEndToEndSessionOnlyToAProjectWhoseEntryOptsIn() throws IOException {
        register("""
                projects:
                  - name: service
                    validation: edi
                  - name: harness
                    validation: edi
                    endToEnd: true
                """);

        assertThat(registry().entryOf(new ProjectName("service")).endToEnd()).isFalse();
        assertThat(registry().entryOf(new ProjectName("harness")).endToEnd()).isTrue();
    }

    @Test
    void runsAProjectOnTheClaudeLoginItsEntryNamesAndOneThatNamesNoneOnTheDefault() throws IOException {
        profile("claude:\n  logins:\n    hobby: { configDirectory: /logins/hobby }\n");
        register("""
                projects:
                  - name: service
                    validation: edi
                  - name: tool
                    validation: edi
                    login: hobby
                  - name: harness
                    validation: edi
                    login: default
                """);

        assertThat(registry().entryOf(new ProjectName("service")).login()).isEqualTo(LoginName.DEFAULT);
        assertThat(registry().entryOf(new ProjectName("tool")).login()).isEqualTo(new LoginName("hobby"));
        assertThat(registry().entries()).extracting(ProjectEntry::login).containsExactly(LoginName.DEFAULT, new LoginName("hobby"), LoginName.DEFAULT);
    }

    @Test
    void refusesARegistryWhoseEntryNamesALoginTheMachineProfileDoesNotName() throws IOException {
        profile("claude:\n  logins:\n    hobby: { configDirectory: /logins/hobby }\n");
        register("projects:\n  - name: service\n    validation: edi\n  - name: tool\n    validation: edi\n    login: garden\n");

        assertThatThrownBy(() -> registry().entries()).isInstanceOf(UnreadableRegistry.class)
                .hasMessageContaining("tool runs on the Claude login garden, which the machine profile does not name under claude.logins.");
        assertThatThrownBy(() -> registry().entryOf(new ProjectName("tool"))).isInstanceOf(UnreadableRegistry.class)
                .hasMessageContaining("tool runs on the Claude login garden");
    }

    @Test
    void readsTheDenyListsAProjectsPushesAreCheckedAgainst() throws IOException {
        register("""
                projects:
                  - name: service
                    validation: edi
                  - name: tool
                    validation: edi
                    denyLists: [harbour-names, crew, crew]
                """);

        assertThat(registry().entries()).extracting(ProjectEntry::denyLists)
                .containsExactly(List.of(), List.of(new DenyListName("harbour-names"), new DenyListName("crew")));
    }

    @Test
    void refusesARegistryWhoseEntryNamesADenyListByAPath() throws IOException {
        register("projects:\n  - name: tool\n    validation: edi\n    denyLists: [../machine.yaml]\n");

        assertThatThrownBy(() -> registry().entries()).isInstanceOf(UnreadableRegistry.class)
                .hasMessageContaining("A deny-list is named in lower-case letters, digits and dashes, and ../machine.yaml is not.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"denylists", "denyList", "DenyLists", "deny-lists", "deny_list", "DENY_LISTS"})
    void refusesANearMissOfTheDenyListsKeyNamingTheKeyToWrite(String key) throws IOException {
        register("projects:\n  - name: service\n    validation: edi\n  - name: tool\n    validation: edi\n    " + key + ": [crew]\n");
        String naming = "tool names " + key + ", which is no key of a registry entry; write denyLists instead, so its pushes are checked against those lists.";

        assertThatThrownBy(() -> registry().entries()).isInstanceOf(UnreadableRegistry.class).hasMessageContaining(naming);
        assertThatThrownBy(() -> registry().entryOf(new ProjectName("tool"))).isInstanceOf(UnreadableRegistry.class).hasMessageContaining(naming);
    }

    @Test
    void ignoresAnyOtherUnknownKeyOfAnEntry() throws IOException {
        register("projects:\n  - name: tool\n    validation: edi\n    blockLists: [crew]\n    denied: [crew]\n");

        assertThat(registry().entries()).extracting(ProjectEntry::denyLists).containsExactly(List.of());
    }

    private ProjectRegistry registry() {
        return new ProjectRegistry(new EdiHome(home), new MachineProfile(new EdiHome(home)));
    }

    private void profile(String yaml) throws IOException {
        Path file = new EdiHome(home).machineProfile();
        Files.createDirectories(file.getParent());
        Files.writeString(file, yaml);
    }

    private void register(String yaml) throws IOException {
        Path file = new EdiHome(home).projectRegistry();
        Files.createDirectories(file.getParent());
        Files.writeString(file, yaml);
    }
}
