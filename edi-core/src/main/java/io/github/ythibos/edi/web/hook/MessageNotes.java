package io.github.ythibos.edi.web.hook;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.RecordedSource;

@Component
class MessageNotes {

    private static final String BETWEEN_NOTES = "\n";

    private final List<MessageNote> inPlace;

    MessageNotes(List<MessageNote> notes) {
        this.inPlace = notes.stream().sorted(Comparator.comparingInt(MessageNote::place)).toList();
    }

    Optional<String> forTheSettledMessages(UUID session, List<TypedMessage> settled) {
        return joined(settled.stream().map(message -> forTheCaptainsMessage(session, typed(message))).flatMap(Optional::stream));
    }

    Optional<String> forTheMessages(UUID session, List<TypedMessage> settled, Prompt prompt) {
        return joined(Stream.concat(forTheSettledMessages(session, settled).stream(), forTheCaptainsMessage(session, prompt).stream()));
    }

    void actedOnTheSettledMessages(UUID session, List<TypedMessage> settled) {
        settled.forEach(message -> inPlace.stream().filter(MessageNote::actsWithoutBeingTold).forEach(note -> note.lineFor(session, message.text())));
    }

    Optional<String> forTheCaptainsMessage(UUID session, Prompt prompt) {
        if (!prompt.isTypedByTheCaptain()) {
            return Optional.empty();
        }
        return joined(inPlace.stream().flatMap(note -> note.lineFor(session, prompt.text()).stream()));
    }

    private static Optional<String> joined(Stream<String> lines) {
        String text = lines.collect(Collectors.joining(BETWEEN_NOTES));
        return text.isEmpty() ? Optional.empty() : Optional.of(text);
    }

    private static Prompt typed(TypedMessage message) {
        return new Prompt(message.text(), RecordedSource.TYPED_BY_A_PERSON);
    }
}
