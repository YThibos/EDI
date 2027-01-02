package io.github.ythibos.edi.adapter.browser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

record FetchedBrowsers(String directory, String releasePrefix) {

    private static final Pattern BETWEEN_NUMBERS = Pattern.compile("\\D+");
    private static final String PLATFORM_PREFIX = "chrome-linux";
    private static final String PROGRAM = "chrome";

    Path in(Path caches) {
        return caches.resolve(directory);
    }

    Optional<Path> newestIn(Path caches) {
        return entriesOf(in(caches), releasePrefix)
                .sorted((one, other) -> Arrays.compare(versionOf(other), versionOf(one)))
                .flatMap(FetchedBrowsers::programOf)
                .findFirst();
    }

    private static Stream<Path> entriesOf(Path directory, String prefix) {
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.filter(entry -> entry.getFileName().toString().startsWith(prefix)).toList().stream();
        } catch (IOException unreadable) {
            return Stream.empty();
        }
    }

    private static long[] versionOf(Path release) {
        return BETWEEN_NUMBERS.splitAsStream(release.getFileName().toString()).filter(number -> !number.isEmpty()).mapToLong(Long::parseLong).toArray();
    }

    private static Stream<Path> programOf(Path release) {
        return entriesOf(release, PLATFORM_PREFIX).map(platform -> platform.resolve(PROGRAM)).filter(WorkersBrowser::isAProgram);
    }
}
