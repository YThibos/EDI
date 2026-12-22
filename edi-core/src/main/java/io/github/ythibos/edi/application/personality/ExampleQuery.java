package io.github.ythibos.edi.application.personality;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.adapter.store.CaptainMessageStore;
import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.ExampleShown;
import io.github.ythibos.edi.domain.personality.Mood;

@Service
public class ExampleQuery {

    private final PersonalConfiguration personal;
    private final CaptainMessageStore messages;

    public ExampleQuery(PersonalConfiguration personal, CaptainMessageStore messages) {
        this.personal = personal;
        this.messages = messages;
    }

    public CaptainsExamples examples() {
        return personal.examples();
    }

    public Optional<ExampleShown> shownWith(UUID session, Optional<Mood> mood) {
        return personal.examples().shownOn(messages.typedCountIn(session), mood);
    }
}
