package io.github.ythibos.edi.web.personality;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.web.hook.MessageNote;
import io.github.ythibos.edi.web.hook.MessageNotePlace;

@Component
class MoodNote implements MessageNote {

    private static final String THE_WORK_STAYS_EXACT = "the outcome, consequence and decision keep their order and stay exact.";

    @Override
    public int place() {
        return MessageNotePlace.MOOD;
    }

    @Override
    public Optional<String> lineFor(UUID session, String message) {
        return Mood.readFrom(message).map(MoodNote::lineAbout);
    }

    private static String lineAbout(Mood mood) {
        return "The captain is " + mood.word() + " in this message: " + mood.howToAnswer() + "; " + THE_WORK_STAYS_EXACT;
    }
}
