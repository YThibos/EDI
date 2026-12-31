package io.github.ythibos.edi.web.hook;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

@Component
class MessageNotes {

    private static final String BETWEEN_NOTES = "\n";

    private final List<MessageNote> inPlace;

    MessageNotes(List<MessageNote> notes) {
        this.inPlace = notes.stream().sorted(Comparator.comparingInt(MessageNote::place)).toList();
    }

    Optional<String> forTheCaptainsMessages(UUID session, List<String> messages) {
        if (messages.isEmpty()) {
            return Optional.empty();
        }
        List<String> earlier = messages.subList(0, messages.size() - 1);
        String lines = Stream.concat(earlier.stream().flatMap(message -> linesOf(MessageNote::actsOnTheMessage, session, message)),
                linesOf(_ -> true, session, messages.getLast())).collect(Collectors.joining(BETWEEN_NOTES));
        return lines.isEmpty() ? Optional.empty() : Optional.of(lines);
    }

    void actOnTheCaptainsMessages(UUID session, List<String> messages) {
        messages.forEach(message -> linesOf(MessageNote::actsOnTheMessage, session, message).toList());
    }

    private Stream<String> linesOf(Predicate<MessageNote> chosen, UUID session, String message) {
        return inPlace.stream().filter(chosen).flatMap(note -> note.lineFor(session, message).stream());
    }
}
