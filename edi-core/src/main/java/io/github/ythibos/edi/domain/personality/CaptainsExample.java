package io.github.ythibos.edi.domain.personality;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public record CaptainsExample(String said, String fit, Set<Scale> traits, Optional<Mood> mood, LocalDate added) {

    public CaptainsExample {
        said = wordsOf(said, "An example holds the captain's line.");
        fit = wordsOf(fit, "An example holds the reply that fit the captain's line.");
        traits = traitsOf(traits);
        Objects.requireNonNull(mood, "An example says whether it carries a mood.");
        Objects.requireNonNull(added, "An example records the day it was kept.");
    }

    public static CaptainsExample kept(String said, String fit, Set<Scale> traits, Optional<Mood> named, LocalDate on) {
        return new CaptainsExample(said, fit, traits, named.or(() -> Mood.readFrom(said)), on);
    }

    public boolean shows(Scale trait) {
        return traits.contains(trait);
    }

    public boolean carries(Mood signed) {
        return mood.filter(signed::equals).isPresent();
    }

    public boolean isTheExchangeOf(CaptainsExample other) {
        return said.equals(other.said) && fit.equals(other.fit);
    }

    private static String wordsOf(String words, String refusal) {
        if (words == null || words.isBlank()) {
            throw new IllegalArgumentException(refusal);
        }
        return words.strip();
    }

    private static Set<Scale> traitsOf(Set<Scale> traits) {
        if (traits == null || traits.isEmpty()) {
            throw new IllegalArgumentException("An example shows at least one trait, such as humour.");
        }
        return Collections.unmodifiableSet(EnumSet.copyOf(traits));
    }
}
