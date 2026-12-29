package io.github.ythibos.edi.domain.exchange;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record MessageName(String value) {

    private static final Pattern WRITTEN = Pattern.compile("(\\d{8}T\\d{6})Z-[A-Za-z0-9][A-Za-z0-9._-]*\\.md");
    private static final DateTimeFormatter NAMED_TIME = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss").withResolverStyle(ResolverStyle.STRICT);

    public MessageName {
        if (!isTheFileNameOfAMessage(value)) {
            throw new IllegalArgumentException("\"" + value + "\" is not the file name of a message in the exchange, such as"
                    + " 20261222T193500Z-hand-over.md.");
        }
    }

    public static Optional<MessageName> ofFile(String fileName) {
        return isTheFileNameOfAMessage(fileName) ? Optional.of(new MessageName(fileName)) : Optional.empty();
    }

    public Instant namedTime() {
        return timeNamedIn(value).orElseThrow();
    }

    private static boolean isTheFileNameOfAMessage(String fileName) {
        return fileName != null && timeNamedIn(fileName).isPresent();
    }

    private static Optional<Instant> timeNamedIn(String fileName) {
        Matcher written = WRITTEN.matcher(fileName);
        if (!written.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDateTime.parse(written.group(1), NAMED_TIME).toInstant(ZoneOffset.UTC));
        } catch (DateTimeParseException impossible) {
            return Optional.empty();
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
