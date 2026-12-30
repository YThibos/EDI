package io.github.ythibos.edi.web.hook;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.primary.Prompt;

@Component
class MessageNotes {

    private static final String BETWEEN_NOTES = "\n";

    private final List<MessageNote> inPlace;

    MessageNotes(List<MessageNote> notes) {
        this.inPlace = notes.stream().sorted(Comparator.comparingInt(MessageNote::place)).toList();
    }

    Optional<String> forTheCaptainsMessage(UUID session, Prompt prompt) {
        if (!prompt.isTypedByTheCaptain()) {
            return Optional.empty();
        }
        List<String> lines = inPlace.stream().flatMap(note -> note.lineFor(session, prompt.text()).stream()).toList();
        return lines.isEmpty() ? Optional.empty() : Optional.of(String.join(BETWEEN_NOTES, lines));
    }
}
