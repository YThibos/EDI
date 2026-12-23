package io.github.ythibos.edi.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class SpeechInstallTest {

    private static final Path REPOSITORY = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize();
    private static final List<String> SCRIPTS = List.of("install.sh", "bundle.sh", "pinned-downloads.sh");
    private static final String MODEL = "kokoro-test.onnx";
    private static final String ESPEAK_NG_WHEEL = "espeakng_loader-test.whl";
    private static final String CUDNN_WHEEL = "nvidia_cudnn-test.whl";
    private static final Map<String, String> ESPEAK_NG_MEMBERS = members("espeakng_loader/__init__.py", "a loader",
            "espeakng_loader/libespeak-ng.so.1", "a library", "espeakng_loader/espeak-ng-data/en_dict", "a dictionary",
            "espeakng_loader/espeak-ng-data/voices/!v/f1", "a variant");
    private static final Map<String, String> CUDNN_MEMBERS = members("nvidia/cudnn/include/cudnn.h", "a header",
            "nvidia/cudnn/lib/libcudnn.so.9", "the cuDNN library", "nvidia/cudnn/lib/libcudnn_ops.so.9", "its operations");
    private static final String CURL_THAT_RECORDS_A_CALL = """
            #!/bin/sh
            echo "$@" >> '%s'
            exit 7
            """;

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    @BeforeEach
    void requireCurlAndUnzip() {
        assumeTrue(InstalledPrograms.answers("curl", "--version"), "the speech scripts fetch with curl, which is not installed");
        assumeTrue(InstalledPrograms.answers("unzip", "-v"), "the speech install unpacks wheels with unzip, which is not installed");
    }

    @Test
    void installsFromTheBundleWithTheNetworkOffWritingNothingOutsideTheHome() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        assertThat(bundle(checkout).exitCode()).isZero();
        deleteTheSources();

        Run installed = run(checkout, onlineSearchPathWithoutTheNetwork(), "install.sh", "--bundle", bundleDirectory().toString());

        assertThat(installed.exitCode()).as(installed.output()).isZero();
        assertThat(speech().resolve("kokoro/" + MODEL)).hasContent("a model");
        assertThat(speech().resolve("espeak-ng/libespeak-ng.so.1")).hasContent("a library");
        assertThat(speech().resolve("espeak-ng/espeak-ng-data/voices/!v/f1")).hasContent("a variant");
        assertThat(speech().resolve("espeak-ng/__init__.py")).doesNotExist();
        assertThat(speech().resolve("cuda")).doesNotExist();
        assertThat(speech().resolve("espeak-ng/SHA256SUMS")).hasContent(sha256Of("a dictionary") + "  espeak-ng-data/en_dict\n"
                + sha256Of("a variant") + "  espeak-ng-data/voices/!v/f1\n" + sha256Of("a library") + "  libespeak-ng.so.1");
        assertThat(installed.output()).contains("espeak-ng is GPL-3.0-or-later: EDI ships no copy of it");
        assertThat(directory.resolve("curl-calls")).doesNotExist();
        assertThat(entriesUnder(directory.resolve("user-home"))).isEmpty();
        assertThat(entriesUnder(directory.resolve("tmp"))).isEmpty();
    }

    @Test
    void installsTheNvidiaLibrariesOnlyWhenTheProfilesSpeechDeviceIsCuda() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        writeTheMachineProfile("machine: lantern\nspeech:\n  engine: kokoro\n  device: cuda   # the graphics card\nconsole:\n  device: cpu\n");

        Run installed = install(checkout);

        assertThat(installed.exitCode()).as(installed.output()).isZero();
        assertThat(speech().resolve("cuda/libcudnn.so.9")).hasContent("the cuDNN library");
        assertThat(speech().resolve("cuda/libcudnn_ops.so.9")).hasContent("its operations");
        assertThat(speech().resolve("cuda/cudnn.h")).doesNotExist();
        assertThat(installed.output()).contains("The NVIDIA libraries come from NVIDIA's own wheels on PyPI, under NVIDIA's licence.");
    }

    @Test
    void readsTheDeviceOfASpeechSectionWrittenOnOneLine() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        writeTheMachineProfile("speech: { engine: kokoro, device: cuda }\n");

        assertThat(install(checkout).exitCode()).isZero();
        assertThat(speech().resolve("cuda/libcudnn.so.9")).exists();
    }

    @Test
    void readsTheDeviceOfAProfileWrittenWithWindowsLineEndingsAndTrailingSpaces() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        writeTheMachineProfile("speech:\r\n  engine: kokoro\r\n\r\n  device: cuda  \r\nconsole:\r\n  device: cpu\r\n");

        Run installed = install(checkout);

        assertThat(installed.exitCode()).as(installed.output()).isZero();
        assertThat(speech().resolve("cuda/libcudnn.so.9")).exists();
    }

    @Test
    void changesNothingOnASecondRun() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        install(checkout);
        List<String> first = snapshotOf(directory.resolve("home"));

        Run second = install(checkout);

        assertThat(second.exitCode()).isZero();
        assertThat(snapshotOf(directory.resolve("home"))).isEqualTo(first);
        assertThat(second.output()).contains(speech().resolve("kokoro") + " already holds the Kokoro model and voices.",
                speech().resolve("espeak-ng") + " already holds the espeak-ng library and its data.").doesNotContain("Installing");
    }

    @Test
    void installsAgainOnlyThePartWithADamagedFile() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        install(checkout);
        Files.writeString(speech().resolve("espeak-ng/espeak-ng-data/en_dict"), "a damaged dictionary");

        Run repaired = install(checkout);

        assertThat(repaired.exitCode()).isZero();
        assertThat(speech().resolve("espeak-ng/espeak-ng-data/en_dict")).hasContent("a dictionary");
        assertThat(repaired.output()).contains("Installing the espeak-ng library and its data", speech().resolve("kokoro") + " already holds");
    }

    @Test
    void refusesADownloadWhoseChecksumDiffersFromThePinAndInstallsNothingOfIt() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        bundle(checkout);
        Files.writeString(bundleDirectory().resolve("kokoro/" + MODEL), "a tampered model");

        Run refused = run(checkout, onlineSearchPathWithoutTheNetwork(), "install.sh", "--bundle", bundleDirectory().toString());

        assertThat(refused.exitCode()).isOne();
        assertThat(refused.output()).contains(MODEL + " from the bundle " + bundleDirectory() + " has the SHA-256 " + sha256Of("a tampered model")
                + ", not the pinned " + sha256Of("a model"));
        assertThat(speech().resolve("kokoro")).doesNotExist();
        assertThat(speech().resolve(".staging")).doesNotExist();
    }

    @Test
    void refusesASpeechDeviceItDoesNotKnow() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        writeTheMachineProfile("speech:\n  device: gpu\n");

        Run refused = install(checkout);

        assertThat(refused.exitCode()).isOne();
        assertThat(refused.output()).contains("speech.device in " + directory.resolve("home/config/machine.yaml") + " is gpu, and it can only be cpu or cuda.");
        assertThat(speech()).doesNotExist();
    }

    @Test
    void keepsWhatTheBundleAlreadyHoldsAndFetchesOnlyWhatItLacks() throws IOException, InterruptedException {
        Path checkout = checkoutPinningTheSources();
        bundle(checkout);
        List<String> first = snapshotOf(bundleDirectory());
        Files.delete(bundleDirectory().resolve("cuda/" + CUDNN_WHEEL));

        Run second = bundle(checkout);

        assertThat(second.exitCode()).isZero();
        assertThat(second.output()).contains("The bundle already holds kokoro/" + MODEL + ".", "Fetching cuda/" + CUDNN_WHEEL + " from file://");
        assertThat(snapshotOf(bundleDirectory())).filteredOn(entry -> !entry.startsWith("cuda")).isEqualTo(
                first.stream().filter(entry -> !entry.startsWith("cuda")).toList());
    }

    private Path checkoutPinningTheSources() throws IOException {
        Path sources = Files.createDirectories(directory.resolve("sources"));
        Files.writeString(sources.resolve(MODEL), "a model");
        wheel(sources.resolve(ESPEAK_NG_WHEEL), ESPEAK_NG_MEMBERS);
        wheel(sources.resolve(CUDNN_WHEEL), CUDNN_MEMBERS);
        Path speechOps = directory.resolve("EDI/ops/speech");
        for (String script : SCRIPTS) {
            StandInScripts.installed(speechOps.resolve(script), Files.readString(REPOSITORY.resolve("ops/speech").resolve(script)));
        }
        Files.writeString(speechOps.resolve("downloads.tsv"), "part\tfile\tsha256\ttakes\tsource\n"
                + pinned("kokoro", sources.resolve(MODEL), "-")
                + pinned("espeak-ng", sources.resolve(ESPEAK_NG_WHEEL), "espeakng_loader/libespeak-ng.so.1 espeakng_loader/espeak-ng-data")
                + pinned("cuda", sources.resolve(CUDNN_WHEEL), "nvidia/cudnn/lib/libcudnn*.so.9"));
        return directory.resolve("EDI");
    }

    private static String pinned(String part, Path source, String takes) throws IOException {
        return String.join("\t", part, source.getFileName().toString(), sha256Of(Files.readAllBytes(source)), takes, source.toUri().toString()) + "\n";
    }

    private static void wheel(Path wheel, Map<String, String> members) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(wheel))) {
            for (Map.Entry<String, String> member : members.entrySet()) {
                zip.putNextEntry(new ZipEntry(member.getKey()));
                zip.write(member.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
    }

    private Run bundle(Path checkout) throws IOException, InterruptedException {
        return run(checkout, System.getenv("PATH"), "bundle.sh", bundleDirectory().toString());
    }

    private Path bundleDirectory() {
        return directory.resolve("bundle");
    }

    private void deleteTheSources() throws IOException {
        try (Stream<Path> sources = Files.list(directory.resolve("sources"))) {
            for (Path source : sources.toList()) {
                Files.delete(source);
            }
        }
    }

    private String onlineSearchPathWithoutTheNetwork() throws IOException {
        Path programs = directory.resolve("programs");
        StandInScripts.installed(programs.resolve("curl"), CURL_THAT_RECORDS_A_CALL.formatted(directory.resolve("curl-calls")));
        return programs + File.pathSeparator + System.getenv("PATH");
    }

    private Run install(Path checkout) throws IOException, InterruptedException {
        return run(checkout, System.getenv("PATH"), "install.sh");
    }

    private Run run(Path checkout, String searchPath, String script, String... arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(checkout.resolve("ops/speech").resolve(script).toString()));
        command.addAll(List.of(arguments));
        ProcessBuilder launch = new ProcessBuilder(command).directory(Files.createDirectories(directory.resolve("elsewhere")).toFile()).redirectErrorStream(true);
        launch.environment().keySet().removeIf(variable -> variable.startsWith("EDI_"));
        launch.environment().put("PATH", searchPath);
        launch.environment().put("EDI_HOME", directory.resolve("home").toString());
        launch.environment().put("HOME", Files.createDirectories(directory.resolve("user-home")).toString());
        launch.environment().put("TMPDIR", Files.createDirectories(directory.resolve("tmp")).toString());
        Process running = processes.register(launch.start());
        running.getOutputStream().close();
        String output = new String(running.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!running.waitFor(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            running.destroyForcibly();
            throw new IOException("ops/speech/" + script + " did not finish within " + Patience.FOR_REAL_WORK.toSeconds() + " seconds");
        }
        return new Run(running.exitValue(), output);
    }

    private Path speech() {
        return directory.resolve("home/speech");
    }

    private void writeTheMachineProfile(String profile) throws IOException {
        Files.createDirectories(directory.resolve("home/config"));
        Files.writeString(directory.resolve("home/config/machine.yaml"), profile);
    }

    private static List<String> snapshotOf(Path root) throws IOException {
        try (Stream<Path> entries = Files.walk(root)) {
            List<String> snapshot = new ArrayList<>();
            for (Path entry : entries.sorted().toList()) {
                BasicFileAttributes attributes = Files.readAttributes(entry, BasicFileAttributes.class);
                snapshot.add(root.relativize(entry) + " " + attributes.fileKey() + " " + attributes.size() + " " + attributes.lastModifiedTime());
            }
            return snapshot;
        }
    }

    private static List<Path> entriesUnder(Path root) throws IOException {
        try (Stream<Path> entries = Files.list(root)) {
            return entries.toList();
        }
    }

    private static Map<String, String> members(String... namesAndContents) {
        Map<String, String> members = new LinkedHashMap<>();
        for (int name = 0; name < namesAndContents.length; name += 2) {
            members.put(namesAndContents[name], namesAndContents[name + 1]);
        }
        return members;
    }

    private static String sha256Of(String content) {
        return sha256Of(content.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256Of(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    }

    private record Run(int exitCode, String output) {
    }
}
