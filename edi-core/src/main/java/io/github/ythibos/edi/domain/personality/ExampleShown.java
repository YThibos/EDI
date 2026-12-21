package io.github.ythibos.edi.domain.personality;

public sealed interface ExampleShown {

    CaptainsExample example();

    record OfTheMood(Mood mood, CaptainsExample example) implements ExampleShown {
    }

    record OfTheTrait(Scale trait, CaptainsExample example) implements ExampleShown {
    }
}
