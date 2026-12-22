package io.github.ythibos.edi.web.personality;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.personality.CaptainsExample;
import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.ExampleChange;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
class ExampleChangeText implements TextPresenter<ExampleChange> {

    @Override
    public Class<ExampleChange> presents() {
        return ExampleChange.class;
    }

    @Override
    public String text(ExampleChange change) {
        return switch (change) {
            case ExampleChange.Kept kept -> keptLine(kept) + madeRoom(kept.madeRoom()) + "\n";
            case ExampleChange.Forgotten forgotten -> "Forgot example " + forgotten.number() + ", " + quoted(forgotten.forgotten().said()) + ": "
                    + counts(forgotten.examples(), forgotten.forgotten()) + ".\n";
        };
    }

    private static String keptLine(ExampleChange.Kept kept) {
        CaptainsExample example = kept.kept();
        if (example.traits().size() == 1) {
            Scale trait = example.traits().iterator().next();
            return "Kept as a " + trait.word() + " example, " + kept.examples().countOf(trait) + " of " + CaptainsExamples.MOST_PER_TRAIT + ".";
        }
        return "Kept as a " + Words.listed(example.traits().stream().map(Scale::word).toList()) + " example: " + counts(kept.examples(), example) + ".";
    }

    private static String madeRoom(List<ExampleChange.MadeRoom> madeRoom) {
        return madeRoom.stream()
                .map(room -> " To make room, the oldest " + room.trait().word() + " example went: " + quoted(room.gone().said()) + ", kept on "
                        + room.gone().added() + ".")
                .collect(Collectors.joining());
    }

    private static String quoted(String words) {
        return "\"" + words + "\"";
    }

    private static String counts(CaptainsExamples examples, CaptainsExample example) {
        return example.traits().stream()
                .map(trait -> trait.word() + " " + examples.countOf(trait) + " of " + CaptainsExamples.MOST_PER_TRAIT)
                .collect(Collectors.joining(", "));
    }
}
