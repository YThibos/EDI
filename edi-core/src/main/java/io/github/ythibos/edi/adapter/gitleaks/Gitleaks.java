package io.github.ythibos.edi.adapter.gitleaks;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.Program;
import io.github.ythibos.edi.domain.publish.HandOutFile;
import io.github.ythibos.edi.domain.publish.PublishFinding;
import io.github.ythibos.edi.domain.publish.PublishRule;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.publish.TextFinding;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import tools.jackson.databind.json.JsonMapper;

@Component
@RegisterReflectionForBinding(GitleaksFinding.class)
public class Gitleaks {

    private static final String STANDARD_RULES_ONLY = """
            [extend]
            useDefault = true
            """;
    private static final int BYTES_READ_WHOLE = 100_000;
    private static final String TOO_LONG_TO_SCAN = String.format(
            Locale.ROOT, "longer than the %,d bytes gitleaks reads whole, so too long to scan for secrets; shorten it", BYTES_READ_WHOLE);

    private final ExternalPrograms programs;
    private final JsonMapper json;

    public Gitleaks(ExternalPrograms programs, JsonMapper json) {
        this.programs = programs;
        this.json = json;
    }

    public List<PublishFinding> secretsIn(Path repository, RevisionRange outgoing) {
        try (ScanWorkspace workspace = ScanWorkspace.create(STANDARD_RULES_ONLY)) {
            programs.run(Program.GITLEAKS, repository, scanArguments(outgoing, workspace)).outputOfSuccess();
            return Stream.of(json.readValue(workspace.report().toFile(), GitleaksFinding[].class))
                    .map(GitleaksFinding::asPublishFinding)
                    .toList();
        }
    }

    public List<TextFinding> secretsIn(RequestText text) {
        try (ScanWorkspace workspace = ScanWorkspace.create(STANDARD_RULES_ONLY)) {
            Path parts = workspace.holding(text);
            programs.run(Program.GITLEAKS, parts, textScanArguments(parts, workspace)).outputOfSuccess();
            return Stream.concat(
                            partsTooLongToReadWhole(text),
                            Stream.of(json.readValue(workspace.report().toFile(), GitleaksFinding[].class)).map(GitleaksFinding::asTextFinding))
                    .toList();
        }
    }

    public List<TextFinding> secretsIn(List<HandOutFile> files) {
        List<HandOutFile> scanned = files.stream().filter(file -> file.part().isScannedForSecrets()).toList();
        try (ScanWorkspace workspace = ScanWorkspace.create(STANDARD_RULES_ONLY)) {
            Path strings = workspace.holdingTheStringsOf(scanned);
            programs.run(Program.GITLEAKS, strings, textScanArguments(strings, workspace)).outputOfSuccess();
            return Stream.of(json.readValue(workspace.report().toFile(), GitleaksFinding[].class))
                    .map(finding -> finding.asHandOutFinding(scanned))
                    .toList();
        }
    }

    private static List<String> scanArguments(RevisionRange outgoing, ScanWorkspace workspace) {
        return List.of(
                "git",
                "--log-opts=" + String.join(" ", outgoing.revisions()),
                "--config=" + workspace.rules(),
                "--gitleaks-ignore-path=" + workspace.directory(),
                "--ignore-gitleaks-allow",
                "--redact",
                "--report-format=json",
                "--report-path=" + workspace.report(),
                "--exit-code=0",
                "--no-banner",
                "--no-color",
                "--log-level=error",
                ".");
    }

    private static List<String> textScanArguments(Path parts, ScanWorkspace workspace) {
        return List.of(
                "dir",
                "--config=" + workspace.rules(),
                "--redact",
                "--report-format=json",
                "--report-path=" + workspace.report(),
                "--exit-code=0",
                "--no-banner",
                "--no-color",
                "--log-level=error",
                parts.toString());
    }

    private static Stream<TextFinding> partsTooLongToReadWhole(RequestText text) {
        return Stream.of(tooLongToReadWhole(RequestText.TITLE, text.title()), tooLongToReadWhole(RequestText.DESCRIPTION, text.description()))
                .flatMap(Optional::stream);
    }

    private static Optional<TextFinding> tooLongToReadWhole(String part, String content) {
        return bytesOf(content) > BYTES_READ_WHOLE
                ? Optional.of(new TextFinding(PublishRule.SECRET, RequestText.placeOfWhole(part), TOO_LONG_TO_SCAN))
                : Optional.empty();
    }

    private static int bytesOf(String content) {
        return content.getBytes(StandardCharsets.UTF_8).length;
    }

    private record ScanWorkspace(Path directory) implements AutoCloseable {

        private static final String TEXT_PARTS = "text";
        private static final String STRINGS = "strings";
        private static final String BETWEEN_STRINGS = "\n\n";
        private static final FileAttribute<Set<PosixFilePermission>> OWNER_ONLY =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"));

        static ScanWorkspace create(String rules) {
            try {
                ScanWorkspace workspace = new ScanWorkspace(Files.createTempDirectory("edi-gitleaks-", OWNER_ONLY));
                Files.writeString(workspace.rules(), rules);
                return workspace;
            } catch (IOException unwritable) {
                throw new UncheckedIOException(unwritable);
            }
        }

        Path rules() {
            return directory.resolve("rules.toml");
        }

        Path report() {
            return directory.resolve("report.json");
        }

        Path holding(RequestText text) {
            try {
                Path parts = Files.createDirectory(directory.resolve(TEXT_PARTS));
                Files.writeString(parts.resolve(RequestText.TITLE), text.title());
                Files.writeString(parts.resolve(RequestText.DESCRIPTION), text.description());
                return parts;
            } catch (IOException unwritable) {
                throw new UncheckedIOException(unwritable);
            }
        }

        Path holdingTheStringsOf(List<HandOutFile> files) {
            try {
                Path strings = Files.createDirectory(directory.resolve(STRINGS));
                for (int file = 0; file < files.size(); file++) {
                    write(files.get(file), strings.resolve(String.valueOf(file)));
                }
                return strings;
            } catch (IOException unwritable) {
                throw new UncheckedIOException(unwritable);
            }
        }

        private static void write(HandOutFile file, Path target) throws IOException {
            try (BufferedWriter writer = Files.newBufferedWriter(target)) {
                for (String string : file.strings()) {
                    writer.write(string);
                    writer.write(BETWEEN_STRINGS);
                }
            }
        }

        @Override
        public void close() {
            try (Stream<Path> everything = Files.walk(directory)) {
                for (Path path : everything.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            } catch (IOException undeletable) {
                throw new UncheckedIOException(undeletable);
            }
        }
    }
}
