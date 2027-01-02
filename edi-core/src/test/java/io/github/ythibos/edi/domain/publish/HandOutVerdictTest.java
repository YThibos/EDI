package io.github.ythibos.edi.domain.publish;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.publish.BuildMachine.MachineName;

class HandOutVerdictTest {

    private static final DenyList DENY_LIST = DenyList.machineWide("# synthetic deny-list\njdoe-at-acme\n");
    private static final BuildMachine RUNNER = new BuildMachine(List.of(
            new MachineName("home directory", "/home/builder"), new MachineName("host name", "runner-7f3a9c"), new MachineName("workspace", "")));
    private static final byte[] BINARY_GAP = {0, 1, 2, (byte) 0xff, 0};

    @Test
    void namesTheStringAndTheRuleOfEachFindingWithoutTheValueItFound() {
        HandOutFile core = HandOutFile.read("edi-core", binaryHolding("lamp", "fitted by jdoe-at-acme", "ran on runner-7f3a9c", "sent to jdoe@acme.example"));

        HandOutVerdict verdict = HandOutVerdict.of(List.of(core), DENY_LIST, RUNNER, List.of());

        assertThat(verdict.allowsHandOut()).isFalse();
        assertThat(verdict.findings()).extracting(TextFinding::rule, TextFinding::place, TextFinding::reason).containsExactly(
                tuple(PublishRule.DENIED_TERM, "string 2 of edi-core", "deny-list entry 2"),
                tuple(PublishRule.BUILD_MACHINE, "string 3 of edi-core", "the building machine's host name"),
                tuple(PublishRule.ACCOUNT, "string 4 of edi-core", "an e-mail address"));
        assertThat(String.join("\n", verdict.report())).doesNotContain("jdoe", "acme", "runner-7f3a9c")
                .endsWith("Refused: the build carries a secret, personal material or strings that were not scanned, so CI hands none of it out.");
    }

    @Test
    void readsTheStringsAJavaHeapKeepsInTwoBytesPerCharacter() {
        HandOutFile core = HandOutFile.read("edi-core", twoBytesPerCharacter("built in /home/builder/work"));

        assertThat(HandOutVerdict.of(List.of(core), DenyList.empty(), RUNNER, List.of()).findings())
                .extracting(TextFinding::rule, TextFinding::place)
                .contains(tuple(PublishRule.BUILD_MACHINE, "string 1 of edi-core"), tuple(PublishRule.PERSONAL_PATH, "string 1 of edi-core"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/home/jdoe/projects", "/Users/jdoe/projects", "/mnt/c/Users/jdoe/projects", "C:\\Users\\jdoe\\projects", "/root/.m2"})
    void refusesAHomePathInAFileTheBuildCompiled(String path) {
        assertThat(findingsIn("edi", path)).containsExactly(tuple(PublishRule.PERSONAL_PATH, "a home path"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.20.30.40", "172.20.1.7", "192.168.1.20", "169.254.3.4", "100.101.102.103"})
    void refusesAPrivateHostAddressInAFileTheBuildCompiled(String address) {
        assertThat(findingsIn("edi-speech", "reached " + address)).containsExactly(tuple(PublishRule.NETWORK_ADDRESS, "a private network address"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"jdoe@acme.example", "mail jdoe@acme.example.", "first.last+edi@mail.acme.example", "(jdoe@a-cme.io)", "jdoe@acme.example1",
        "jdoe@acme.example-", "jdoe@acme.example.2", "jdoe@1.2.example"})
    void refusesAnEMailAddressInAFileTheBuildCompiled(String string) {
        assertThat(findingsIn("edi-core", string)).containsExactly(tuple(PublishRule.ACCOUNT, "an e-mail address"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"@Override", "jdoe@localhost", "jdoe@acme.c", "jdoe@acme..example", "jdoe@.example", "x@1.2", "jdoe@acme.2example"})
    void acceptsAnAtSignThatNamesNoMailDomain(String string) {
        assertThat(findingsIn("edi-core", string)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.0.0.0", "192.168.0.0", "172.16.0.0", "192.168.1.255", "127.0.0.1", "2.5.4.10", "25.6.5.1", "/home/[^/\\s]+", "/root",
        "io.github.ythibos.edi"})
    void acceptsTheRangesPatternsAndVersionsTheExecutablesCarry(String string) {
        assertThat(findingsIn("edi-core", string)).isEmpty();
    }

    @Test
    void checksALicenceAndAnUpstreamLibraryOnlyForTheDenyListAndTheBuildingMachine() {
        List<HandOutFile> files = List.of(
                HandOutFile.read("licences/console-third-party.txt", binaryHolding("Copyright jdoe@acme.example", "jdoe-at-acme")),
                HandOutFile.read("lib/libonnxruntime.so", binaryHolding("/home/scratch.jdoe_sw/onnxruntime", "/home/builder/cache")));

        assertThat(HandOutVerdict.of(files, DENY_LIST, RUNNER, List.of()).findings()).extracting(TextFinding::rule, TextFinding::place).containsExactly(
                tuple(PublishRule.DENIED_TERM, "string 2 of licences/console-third-party.txt"),
                tuple(PublishRule.BUILD_MACHINE, "string 2 of lib/libonnxruntime.so"));
    }

    @Test
    void scansForSecretsEverythingButTheUpstreamLibraries() {
        assertThat(List.of("edi", "edi-core", "edi-speech", "lib/libworld.so", "LICENSE", "licences/world-LICENSE.txt"))
                .allMatch(name -> HandOutFile.read(name, new byte[0]).part().isScannedForSecrets());
        assertThat(HandOutFile.read("lib/libonnxruntime_providers_cuda.so", new byte[0]).part().isScannedForSecrets()).isFalse();
    }

    @Test
    void clearsABuildWithoutFindings() {
        HandOutVerdict verdict = HandOutVerdict.of(List.of(HandOutFile.read("edi", binaryHolding("edi 0.1.0"))), DENY_LIST, RUNNER, List.of());

        assertThat(verdict.allowsHandOut()).isTrue();
        assertThat(verdict.report()).containsExactly("Clear: no secret and no personal material in the build CI hands out.");
    }

    private static List<Tuple> findingsIn(String name, String string) {
        return HandOutVerdict.of(List.of(HandOutFile.read(name, binaryHolding(string))), DenyList.empty(), RUNNER, List.of()).findings().stream()
                .map(finding -> tuple(finding.rule(), finding.reason()))
                .toList();
    }

    private static byte[] binaryHolding(String... strings) {
        ByteArrayOutputStream binary = new ByteArrayOutputStream();
        for (String string : strings) {
            binary.writeBytes(BINARY_GAP);
            binary.writeBytes(string.getBytes(StandardCharsets.US_ASCII));
        }
        binary.writeBytes(BINARY_GAP);
        return binary.toByteArray();
    }

    private static byte[] twoBytesPerCharacter(String string) {
        ByteArrayOutputStream binary = new ByteArrayOutputStream();
        binary.writeBytes(BINARY_GAP);
        binary.writeBytes(string.getBytes(StandardCharsets.UTF_16LE));
        binary.writeBytes(BINARY_GAP);
        return binary.toByteArray();
    }
}
