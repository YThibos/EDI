package io.github.ythibos.edi.adapter.gitleaks;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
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
    private static final String TEXT_RULES = STANDARD_RULES_ONLY + ScannedText.END_OF_TEXT_RULE;
    private static final String TOO_LONG_TO_SCAN = String.format(
            Locale.ROOT, "longer than the %,d bytes the scan reads whole, so too long to scan for secrets; shorten it", ScannedText.LONGEST);
    private static final String SKIPPED =
            "not scanned for secrets, since gitleaks skipped it, as it skips a binary file, an archive and any file in a directory on its allowlist";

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
        List<ScannedText> parts = List.of(new ScannedText(RequestText.TITLE, text.title()), new ScannedText(RequestText.DESCRIPTION, text.description()));
        TextScan scan = scanOf(parts.stream());
        return Stream.concat(partsNotReadWhole(parts, scan), scan.secrets().stream().map(GitleaksFinding::asTextFinding)).toList();
    }

    public List<TextFinding> secretsIn(List<HandOutFile> files) {
        List<StringBatch> batches = StringBatch.of(files.stream().filter(file -> file.part().isScannedForSecrets()).toList());
        TextScan scan = scanOf(textsOf(batches));
        return Stream.concat(batchesSkipped(batches, scan), scan.secrets().stream().map(finding -> finding.asHandOutFinding(batches))).distinct().toList();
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

    private TextScan scanOf(Stream<ScannedText> texts) {
        try (ScanWorkspace workspace = ScanWorkspace.create(TEXT_RULES)) {
            Path files = workspace.holding(texts);
            programs.run(Program.GITLEAKS, files, textScanArguments(files, workspace)).outputOfSuccess();
            return TextScan.of(json.readValue(workspace.report().toFile(), GitleaksFinding[].class));
        }
    }

    private static List<String> textScanArguments(Path files, ScanWorkspace workspace) {
        return List.of(
                "dir",
                "--config=" + workspace.rules(),
                "--ignore-gitleaks-allow",
                "--redact",
                "--report-format=json",
                "--report-path=" + workspace.report(),
                "--exit-code=0",
                "--no-banner",
                "--no-color",
                "--log-level=error",
                files.toString());
    }

    private static Stream<TextFinding> partsNotReadWhole(List<ScannedText> parts, TextScan scan) {
        return parts.stream().flatMap(part -> whyNotReadWhole(part, scan)
                .map(reason -> new TextFinding(PublishRule.SECRET, RequestText.placeOfWhole(part.name()), reason))
                .stream());
    }

    private static Optional<String> whyNotReadWhole(ScannedText part, TextScan scan) {
        if (part.isTooLongToReadWhole()) {
            return Optional.of(TOO_LONG_TO_SCAN);
        }
        return scan.skipped(part.name()) ? Optional.of(SKIPPED) : Optional.empty();
    }

    private static Stream<ScannedText> textsOf(List<StringBatch> batches) {
        return IntStream.range(0, batches.size()).mapToObj(batch -> new ScannedText(nameOf(batch), batches.get(batch).text()));
    }

    private static String nameOf(int batch) {
        return String.valueOf(batch);
    }

    private static Stream<TextFinding> batchesSkipped(List<StringBatch> batches, TextScan scan) {
        return IntStream.range(0, batches.size())
                .filter(batch -> scan.skipped(nameOf(batch)))
                .mapToObj(batch -> new TextFinding(PublishRule.SECRET, batches.get(batch).place(), SKIPPED));
    }

    private record ScanWorkspace(Path directory) implements AutoCloseable {

        private static final String TEXTS = "texts";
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

        Path holding(Stream<ScannedText> texts) {
            try {
                Path files = Files.createDirectory(directory.resolve(TEXTS));
                for (ScannedText text : (Iterable<ScannedText>) texts::iterator) {
                    Files.writeString(files.resolve(text.name()), text.asHandedToGitleaks());
                }
                return files;
            } catch (IOException unwritable) {
                throw new UncheckedIOException(unwritable);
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
