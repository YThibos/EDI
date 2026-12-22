package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.application.dispatch.DispatchOutcome;
import io.github.ythibos.edi.application.dispatch.DispatchRequest;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskState;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import io.github.ythibos.edi.web.PresenterFixtures;

@Tag("adapter")
class ValidationServiceProxyGuardTest {

    private static final String PROXIED = "Environment=\"HTTPS_PROXY=http://proxy.example.org:3128\"";
    private static final String SERVICE = "no-mistakes-daemon-0a1b2c3d.service";

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareAHomeWithProjects() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        home.storing(List.of(WorkerFixtures.queuedShip("fit-lamp", "harness", "HRN-3")));
    }

    @Test
    void refusesADispatchWhileTheServiceNamesAProxyTheMachineDoesNotAndNamesTheVariableBothValuesAndTheRepair() throws IOException {
        home.installingTheValidationService(PROXIED);

        assertThatThrownBy(() -> dispatch("fit-lamp"))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.VALIDATION_SERVICE_PROXY))
                .hasMessage("No worker starts: The validation service " + SERVICE + " runs with proxy settings other than this machine's:"
                        + " HTTPS_PROXY is http://proxy.example.org:3128 in the service and not set on this machine."
                        + " Correct or remove the proxy Environment lines of the service definition, then run systemctl --user daemon-reload"
                        + " and systemctl --user restart " + SERVICE + "; the repair is the captain's.");

        assertThat(home.runtime().launches()).isEmpty();
        assertThat(home.dispatches().of(new TaskId("fit-lamp"))).isEmpty();
        assertThat(home.tasks().get(new TaskId("fit-lamp")).state()).isEqualTo(TaskState.QUEUED);
    }

    @Test
    void namesEveryVariableThatDiffersWithTheValueOnEachSide() throws IOException {
        home.installingTheValidationService("Environment=\"http_proxy=http://old.example.org:3128\" \"NO_PROXY=localhost\"");
        home.machineEnvironment().putAll(Map.of("HTTP_PROXY", "http://new.example.org:8080", "NO_PROXY", "localhost"));

        assertThatThrownBy(() -> dispatch("fit-lamp")).isInstanceOf(Refusal.class)
                .hasMessageContaining("http_proxy is http://old.example.org:3128 in the service and http://new.example.org:8080 on this machine")
                .hasMessageNotContaining("NO_PROXY");
    }

    @Test
    void dispatchesAndSaysNothingWhenTheServiceAgreesWithTheMachine() throws IOException {
        home.installingTheValidationService("Environment=\"HTTPS_PROXY=http://proxy.example.org:3128\" \"NO_PROXY=localhost\"");
        home.machineEnvironment().putAll(Map.of("HTTPS_PROXY", "http://proxy.example.org:3128", "NO_PROXY", "localhost", "PATH", "/usr/bin"));

        DispatchOutcome outcome = dispatch("fit-lamp");

        assertThat(outcome.wasDeferred()).isFalse();
        assertThat(home.validationServiceProxyGuard().notice()).isEmpty();
    }

    @Test
    void dispatchesAndSaysNothingWhenTheServiceWritesThePercentSignOfTheMachinesPasswordTwice() throws IOException {
        home.installingTheValidationService("Environment=\"HTTPS_PROXY=http://jdoe:s3cr%%40t@proxy.example.org:3128\"");
        home.machineEnvironment().put("HTTPS_PROXY", "http://jdoe:s3cr%40t@proxy.example.org:3128");

        assertThat(dispatch("fit-lamp").wasDeferred()).isFalse();
        assertThat(home.validationServiceProxyGuard().notice()).isEmpty();
    }

    @Test
    void withdrawsADeferredDispatchInsteadOfLaunchingItWhileTheSettingsDiffer() throws IOException {
        home.registering("""
                projects:
                  - name: harness
                    tracker: { kind: edi, projectKey: HRN }
                    forge: { kind: github, path: example-owner/harness, account: example-owner }
                    base: main
                    capacity: 1
                """);
        home.storing(List.of(WorkerFixtures.queuedShip("fit-horn", "harness", "HRN-4")));
        Worker lamp = dispatch("fit-lamp").launched().worker();
        assertThat(dispatch("fit-horn").wasDeferred()).isTrue();
        WorkerFixtures.opensTheDraftOf(home, lamp);
        home.recordStatus().report(lamp.id(), StatusState.DONE, null, null, "The lamp is fitted.");
        home.installingTheValidationService(PROXIED);

        assertThat(home.launchDeferredDispatches().launchWhereThereIsRoom()).isEmpty();

        TaskId horn = new TaskId("fit-horn");
        assertThat(home.workers().latestOf(horn)).isEmpty();
        assertThat(home.dispatches().deferred()).isEmpty();
        assertThat(home.tasks().get(horn).state()).isEqualTo(TaskState.QUEUED);
        assertThat(home.eventTypesOf(horn)).containsExactly("DispatchDeferred", "DeferredLaunchFailed");
        assertThat(home.wakes().unacknowledged()).extracting(Object::toString).anyMatch(wake -> wake.contains("No worker starts: The validation service " + SERVICE));
    }

    @Test
    void dispatchesAndSaysNothingWhenNoServiceIsInstalled() {
        DispatchOutcome outcome = dispatch("fit-lamp");

        assertThat(outcome.wasDeferred()).isFalse();
        assertThat(home.validationServiceProxyGuard().notice()).isEmpty();
    }

    @Test
    void dispatchesAProjectNoMistakesDoesNotValidateWhateverTheServiceHolds() throws IOException {
        WorkerFixtures.harnessWith(home, "validation: edi");
        home.installingTheValidationService(PROXIED);

        assertThat(dispatch("fit-lamp").wasDeferred()).isFalse();
        assertThat(home.validationServiceProxyGuard().notice()).isNotEmpty();
    }

    @Test
    void refusesAShipDeliveredForDraftReviewOnAProjectThatDeliversOnALocalBranch() throws IOException {
        WorkerFixtures.harnessWith(home, "delivery: local-branch");
        home.storing(List.of(WorkerFixtures.queuedShip("fit-horn", "harness", "HRN-4", DeliveryMode.DRAFT_REVIEW)));
        home.installingTheValidationService(PROXIED);

        assertThatThrownBy(() -> dispatch("fit-horn"))
                .isInstanceOfSatisfying(Refusal.class, refusal -> assertThat(refusal.rule()).isEqualTo(Rule.VALIDATION_SERVICE_PROXY));
        assertThat(dispatch("fit-lamp").wasDeferred()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(names = "DRAFT_REVIEW", mode = EnumSource.Mode.EXCLUDE)
    void dispatchesAShipDeliveredWithoutADraftForReviewOnAProjectNoMistakesValidates(DeliveryMode delivery) throws IOException {
        home.storing(List.of(WorkerFixtures.queuedShip("fit-horn", "harness", "HRN-4", delivery)));
        home.installingTheValidationService(PROXIED);

        assertThat(dispatch("fit-horn").wasDeferred()).isFalse();
    }

    @Test
    void hidesTheUserAndThePasswordOfAProxyAddressInTheRefusalAndTheNotice() throws IOException {
        home.installingTheValidationService("Environment=\"HTTPS_PROXY=http://jdoe:s3cr%%40t@proxy.example.org:3128\"");
        home.machineEnvironment().put("HTTPS_PROXY", "http://other:hunter2@elsewhere.example.org:3128");

        assertThatThrownBy(() -> dispatch("fit-lamp")).isInstanceOf(Refusal.class)
                .hasMessageContaining("http://***@proxy.example.org:3128")
                .hasMessageContaining("http://***@elsewhere.example.org:3128")
                .hasMessageNotContaining("jdoe").hasMessageNotContaining("s3cr").hasMessageNotContaining("other:").hasMessageNotContaining("hunter2");
        assertThat(String.join("\n", home.validationServiceProxyGuard().notice())).doesNotContain("jdoe", "s3cr", "hunter2");
    }

    @Test
    void showsTheDifferenceInTheSessionStartDigest() throws IOException {
        home.installingTheValidationService(PROXIED);

        String digest = PresenterFixtures.sessionStartDigestText().text(home.sessionStartDigest().digestFor(UUID.randomUUID(), home.home().root()));

        assertThat(digest).contains("The validation service " + SERVICE + " runs with proxy settings other than this machine's: HTTPS_PROXY is"
                + " http://proxy.example.org:3128 in the service and not set on this machine.");
    }

    @Test
    void showsTheDifferenceEvenWhenTheProjectRegistryCannotBeRead() throws IOException {
        home.registering("projects: [");
        home.installingTheValidationService(PROXIED);

        assertThat(home.validationServiceProxyGuard().notice()).singleElement().asString().contains("HTTPS_PROXY is http://proxy.example.org:3128 in the service");
    }

    @Test
    void comparesTheServiceWithTheProfilesProxyInsteadOfTheEnvironmentWhenTheProfileNamesOne() throws IOException {
        home.installingTheValidationService(PROXIED);
        home.machineEnvironment().put("HTTPS_PROXY", "http://proxy.example.org:3128");
        home.writing("config/machine.yaml", Files.readString(home.home().machineProfile()) + "proxy:\n  https: http://profile.example.org:3128\n");

        assertThat(home.validationServiceProxyGuard().notice()).singleElement().asString()
                .contains("HTTPS_PROXY is http://proxy.example.org:3128 in the service and http://profile.example.org:3128 on this machine");
    }

    @Test
    void neverBlocksADispatchOnAMachineWithoutSystemdAndSaysOnceThatItCouldNotCompare() {
        var guard = home.validationServiceProxyGuard(home.validationServiceOnAMachineWithoutSystemd());

        guard.requireAgreementFor(home.tasks().get(new TaskId("fit-lamp")), home.registry().entryOf(new ProjectName("harness")));
        List<String> first = guard.notice();
        List<String> second = guard.notice();

        assertThat(first).containsExactly("The proxy settings of the validation service could not be compared with this machine's:"
                + " this machine does not run systemd, which holds the service definition.");
        assertThat(second).isEmpty();
    }

    @Test
    void neverBlocksADispatchWhenTheServiceDefinitionCannotBeRead() throws IOException {
        home.installingTheValidationService(PROXIED);
        Path definition = home.validationServiceDirectory().resolve(SERVICE);
        Files.delete(definition);
        Files.createDirectory(definition);

        assertThat(dispatch("fit-lamp").wasDeferred()).isFalse();
        assertThat(home.validationServiceProxyGuard().notice()).singleElement().asString()
                .startsWith("The proxy settings of the validation service could not be compared with this machine's: the service definition cannot be read");
    }

    @Test
    void neverRewritesTheServiceDefinition() throws IOException {
        home.installingTheValidationService(PROXIED);
        Path definition = home.validationServiceDirectory().resolve(SERVICE);
        String before = Files.readString(definition);

        assertThatThrownBy(() -> dispatch("fit-lamp")).isInstanceOf(Refusal.class);
        home.validationServiceProxyGuard().notice();

        assertThat(Files.readString(definition)).isEqualTo(before);
        assertThat(home.validationServiceDirectory()).isDirectoryContaining(path -> path.getFileName().toString().equals(SERVICE));
    }

    private DispatchOutcome dispatch(String task) {
        DispatchRequest request = new DispatchRequest(new CategoryId("implementation"), "", List.of(), null);
        return home.dispatchTask().dispatch(TaskReference.parse(task), request, CallingSession.UNNAMED, Actor.PRIMARY);
    }
}
