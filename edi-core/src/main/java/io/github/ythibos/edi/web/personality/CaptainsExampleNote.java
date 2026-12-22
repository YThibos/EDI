package io.github.ythibos.edi.web.personality;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.InvalidConfiguration;
import io.github.ythibos.edi.application.personality.ExampleQuery;
import io.github.ythibos.edi.domain.personality.ExampleShown;
import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.web.hook.MessageNote;
import io.github.ythibos.edi.web.hook.MessageNotePlace;

@Component
class CaptainsExampleNote implements MessageNote {

    private static final String A_REGISTER_NEVER_A_SCRIPT = ", a register to match and never a line to repeat: the captain wrote ";

    private final ExampleQuery examples;

    CaptainsExampleNote(ExampleQuery examples) {
        this.examples = examples;
    }

    @Override
    public int place() {
        return MessageNotePlace.EXAMPLE;
    }

    @Override
    public Optional<String> lineFor(UUID session, String message) {
        return new Prompt(message).isTypedByTheCaptain() ? exampleFor(session, message) : Optional.empty();
    }

    private Optional<String> exampleFor(UUID session, String message) {
        try {
            return examples.shownWith(session, Mood.readFrom(message)).map(CaptainsExampleNote::lineAbout);
        } catch (InvalidConfiguration unreadable) {
            return Optional.of("The captain's kept exchanges cannot be read, so tell the captain: " + unreadable.getMessage());
        }
    }

    private static String lineAbout(ExampleShown shown) {
        return whyItIsShown(shown) + A_REGISTER_NEVER_A_SCRIPT + quoted(shown.example().said()) + ", and this fit: " + quoted(shown.example().fit()) + ".";
    }

    private static String whyItIsShown(ExampleShown shown) {
        return switch (shown) {
            case ExampleShown.OfTheMood _ -> "One of the captain's own exchanges in this mood";
            case ExampleShown.OfTheTrait ofTheTrait -> "One of the captain's own exchanges that shows your " + ofTheTrait.trait().word();
        };
    }

    private static String quoted(String words) {
        return "\"" + words + "\"";
    }
}
