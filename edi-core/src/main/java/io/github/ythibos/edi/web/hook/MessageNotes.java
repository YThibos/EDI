package io.github.ythibos.edi.web.hook;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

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
        List<String> lines = settled.stream().map(message -> forTheCaptainsMessage(session, typed(message))).flatMap(Optional::stream).toList();
        return lines.isEmpty() ? Optional.empty() : Optional.of(String.join(BETWEEN_NOTES, lines));
    }

    void actedOnTheSettledMessages(UUID session, List<TypedMessage> settled) {
        settled.forEach(message -> inPlace.stream().filter(MessageNote::actsWithoutBeingTold).forEach(note -> note.lineFor(session, message.text())));
    }

    Optional<String> forTheCaptainsMessage(UUID session, Prompt prompt) {
        if (!prompt.isTypedByTheCaptain()) {
            return Optional.empty();
        }
        List<String> lines = inPlace.stream().flatMap(note -> note.lineFor(session, prompt.text()).stream()).toList();
        return lines.isEmpty() ? Optional.empty() : Optional.of(String.join(BETWEEN_NOTES, lines));
    }

    private static Prompt typed(TypedMessage message) {
        return new Prompt(message.text(), RecordedSource.TYPED_BY_A_PERSON);
    }
}
