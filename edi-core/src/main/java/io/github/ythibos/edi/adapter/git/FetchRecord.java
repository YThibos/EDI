package io.github.ythibos.edi.adapter.git;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Predicate;

final class FetchRecord {

    private static final String FETCHED_FROM = " of ";

    private FetchRecord() {
    }

    static Optional<Instant> fetchedAt(Path record, Predicate<String> source) {
        if (!Files.isRegularFile(record, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        try {
            return Files.readAllLines(record).stream().map(FetchRecord::fetchedSourceOf).anyMatch(source)
                    ? Optional.of(Files.getLastModifiedTime(record).toInstant())
                    : Optional.empty();
        } catch (IOException unreadable) {
            return Optional.empty();
        }
    }

    private static String fetchedSourceOf(String fetched) {
        String described = fetched.substring(fetched.lastIndexOf('\t') + 1);
        int source = described.lastIndexOf(FETCHED_FROM);
        return source < 0 ? described : described.substring(source + FETCHED_FROM.length());
    }
}
