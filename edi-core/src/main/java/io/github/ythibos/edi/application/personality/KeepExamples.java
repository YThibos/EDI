package io.github.ythibos.edi.application.personality;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.personality.CaptainsExample;
import io.github.ythibos.edi.domain.personality.ExampleChange;
import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.personality.Scale;

@Service
public class KeepExamples {

    private final PersonalConfiguration personal;
    private final Clock clock;

    public KeepExamples(PersonalConfiguration personal, Clock clock) {
        this.personal = personal;
        this.clock = clock;
    }

    public ExampleChange.Kept keep(String said, String fit, Set<Scale> traits, Optional<Mood> mood) {
        ExampleChange.Kept kept = personal.examples().keeping(CaptainsExample.kept(said, fit, traits, mood, today()));
        personal.keep(kept.examples());
        return kept;
    }

    public ExampleChange.Forgotten forget(int number) {
        ExampleChange.Forgotten forgotten = personal.examples().forgetting(number);
        personal.keep(forgotten.examples());
        return forgotten;
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.now(), clock.zone());
    }
}
