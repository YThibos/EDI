package io.github.ythibos.edi.web.personality;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.InvalidConfiguration;
import io.github.ythibos.edi.application.personality.PersonalityQuery;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.web.hook.MessageNote;
import io.github.ythibos.edi.web.hook.MessageNotePlace;

@Component
class PersonalityReminder implements MessageNote {

    private final PersonalityQuery personality;

    PersonalityReminder(PersonalityQuery personality) {
        this.personality = personality;
    }

    @Override
    public int place() {
        return MessageNotePlace.REMINDER;
    }

    @Override
    public Optional<String> lineFor(UUID session, String message) {
        return new Prompt(message).isTypedByTheCaptain() ? Optional.of(reminder()) : Optional.empty();
    }

    private String reminder() {
        try {
            return PersonalityReminderText.of(personality.current());
        } catch (InvalidConfiguration unreadable) {
            return PersonalityReminderText.unreadable(unreadable.getMessage());
        }
    }
}
