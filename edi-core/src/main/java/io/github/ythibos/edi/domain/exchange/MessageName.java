package io.github.ythibos.edi.domain.exchange;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record MessageName(String value) {

    private static final Pattern WRITTEN = Pattern.compile("(\\d{8}T\\d{6})Z-[A-Za-z0-9][A-Za-z0-9._-]*\\.md");
    private static final DateTimeFormatter NAMED_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");

    public MessageName {
        if (value == null || !WRITTEN.matcher(value).matches()) {
            throw new IllegalArgumentException("\"" + value + "\" is not the file name of a message in the exchange, such as"
                    + " 20261222T193500Z-hand-over.md.");
        }
    }

    public static Optional<MessageName> ofFile(String fileName) {
        return WRITTEN.matcher(fileName).matches() ? Optional.of(new MessageName(fileName)) : Optional.empty();
    }

    public Instant namedTime() {
        Matcher written = WRITTEN.matcher(value);
        written.matches();
        return LocalDateTime.parse(written.group(1), NAMED_TIME).toInstant(ZoneOffset.UTC);
    }

    @Override
    public String toString() {
        return value;
    }
}
