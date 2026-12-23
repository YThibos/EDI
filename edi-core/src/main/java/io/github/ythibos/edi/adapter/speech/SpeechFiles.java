package io.github.ythibos.edi.adapter.speech;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.speech.SpeechPart;
import io.github.ythibos.edi.domain.speech.SpeechPartState;

@Component
public class SpeechFiles {

    public static final String CHECKSUMS = "SHA256SUMS";

    private static final Pattern CHECKSUM_LINE = Pattern.compile("([0-9a-f]{64}) [ *](.+)");

    private final Path directory;

    public SpeechFiles(EdiHome home) {
        this.directory = home.speech();
    }

    public Path directory() {
        return directory;
    }

    public SpeechPartState stateOf(SpeechPart part) {
        Path installed = directory.resolve(part.directory());
        Path checksums = installed.resolve(CHECKSUMS);
        if (!Files.isRegularFile(checksums)) {
            return SpeechPartState.notInstalled(part);
        }
        Map<FileCondition, List<String>> files = recordedIn(checksums).stream().collect(Collectors.groupingBy(
                recorded -> recorded.conditionIn(installed), () -> new EnumMap<>(FileCondition.class),
                Collectors.mapping(recorded -> part.directory() + "/" + recorded.file(), Collectors.toList())));
        return SpeechPartState.checked(part, files.getOrDefault(FileCondition.MISSING, List.of()), files.getOrDefault(FileCondition.DAMAGED, List.of()));
    }

    private static List<RecordedChecksum> recordedIn(Path checksums) {
        try {
            return Files.readAllLines(checksums).stream().filter(line -> !line.isBlank()).map(RecordedChecksum::of).toList();
        } catch (IOException | UncheckedIOException unreadable) {
            return List.of(RecordedChecksum.UNREADABLE);
        }
    }

    private enum FileCondition {
        INTACT,
        MISSING,
        DAMAGED
    }

    private record RecordedChecksum(String file, String sha256) {

        static final RecordedChecksum UNREADABLE = new RecordedChecksum(CHECKSUMS, "");

        static RecordedChecksum of(String line) {
            Matcher recorded = CHECKSUM_LINE.matcher(line);
            return recorded.matches() ? new RecordedChecksum(recorded.group(2), recorded.group(1)) : UNREADABLE;
        }

        FileCondition conditionIn(Path installed) {
            Path installedFile = installed.resolve(file);
            if (!Files.isRegularFile(installedFile)) {
                return FileCondition.MISSING;
            }
            return sha256.equals(sha256Of(installedFile)) ? FileCondition.INTACT : FileCondition.DAMAGED;
        }

        private static String sha256Of(Path file) {
            MessageDigest digest = sha256Digest();
            try (InputStream content = new DigestInputStream(Files.newInputStream(file), digest)) {
                content.transferTo(OutputStream.nullOutputStream());
                return HexFormat.of().formatHex(digest.digest());
            } catch (IOException unreadable) {
                return "";
            }
        }

        private static MessageDigest sha256Digest() {
            try {
                return MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException missing) {
                throw new IllegalStateException("Every Java platform provides SHA-256.", missing);
            }
        }
    }
}
