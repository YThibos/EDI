package io.github.ythibos.edi.domain.exchange;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public record MessageHeader(Map<String, String> fields) {

    private static final String FENCE = "---";
    private static final String SEPARATOR = ":";
    private static final Set<String> YES = Set.of("yes", "true");

    public MessageHeader {
        fields = Map.copyOf(fields);
    }

    public static MessageHeader of(String message) {
        List<String> lines = message.lines().toList();
        return opensWithAFence(lines) ? new MessageHeader(fieldsWithin(lines)) : new MessageHeader(Map.of());
    }

    public boolean isAddressedTo(InstanceName instance) {
        return instance.value().equals(fields.get("to"));
    }

    public ExchangeMessage message(MessageName name, InstanceName sender) {
        return new ExchangeMessage(name, sender, sentOr(name.namedTime()), wantsAReply(), true);
    }

    private static boolean opensWithAFence(List<String> lines) {
        return !lines.isEmpty() && lines.getFirst().strip().equals(FENCE);
    }

    private static Map<String, String> fieldsWithin(List<String> lines) {
        Map<String, String> fields = new HashMap<>();
        lines.stream()
                .skip(1)
                .takeWhile(line -> !line.strip().equals(FENCE))
                .filter(line -> line.contains(SEPARATOR))
                .forEach(line -> fields.putIfAbsent(nameOf(line), valueOf(line)));
        return fields;
    }

    private static String nameOf(String field) {
        return field.substring(0, field.indexOf(SEPARATOR)).strip();
    }

    private static String valueOf(String field) {
        return field.substring(field.indexOf(SEPARATOR) + 1).strip();
    }

    private Instant sentOr(Instant named) {
        try {
            return Optional.ofNullable(fields.get("sent")).map(Instant::parse).orElse(named);
        } catch (DateTimeParseException unreadable) {
            return named;
        }
    }

    private boolean wantsAReply() {
        return YES.contains(fields.getOrDefault("needs-reply", "").toLowerCase(Locale.ROOT));
    }
}
