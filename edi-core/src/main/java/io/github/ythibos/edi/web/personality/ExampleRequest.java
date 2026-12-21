package io.github.ythibos.edi.web.personality;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.web.RequestValues;

record ExampleRequest(String said, String fit, List<String> traits, String mood) {

    String saidByTheCaptain() {
        return RequestValues.required(said, "said, the captain's line");
    }

    String replyThatFit() {
        return RequestValues.required(fit, "fit, the reply that fit the captain's line");
    }

    Set<Scale> traitsShown() {
        List<Scale> named = RequestValues.each(traits, Scale::named);
        return named.isEmpty() ? Set.of() : EnumSet.copyOf(named);
    }

    Optional<Mood> moodNamed() {
        return Optional.ofNullable(RequestValues.optional(mood, Mood::named));
    }
}
