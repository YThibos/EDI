package io.github.ythibos.edi.web.personality;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.personality.CaptainsExample;
import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
class CaptainsExamplesText implements TextPresenter<CaptainsExamples> {

    private static final String INDENT = "   ";

    @Override
    public Class<CaptainsExamples> presents() {
        return CaptainsExamples.class;
    }

    @Override
    public String text(CaptainsExamples examples) {
        if (examples.isEmpty()) {
            return "No example of the captain's is kept yet.\n";
        }
        List<CaptainsExample> kept = examples.inOrderKept();
        return Stream.of(
                Stream.of(Words.counted("The captain's examples", kept.size())),
                IntStream.range(0, kept.size()).mapToObj(index -> entry(index + 1, kept.get(index))),
                Stream.of("Per trait, of " + CaptainsExamples.MOST_PER_TRAIT + " each: " + countsOf(examples)))
                .flatMap(lines -> lines)
                .collect(Collectors.joining("\n", "", "\n"));
    }

    private static String entry(int number, CaptainsExample example) {
        return number + ". " + traitsOf(example) + example.mood().map(Mood::word).map(mood -> ", " + mood).orElse("") + ", kept on " + example.added()
                + "\n" + INDENT + "said: \"" + example.said() + "\""
                + "\n" + INDENT + "fit: \"" + example.fit() + "\"";
    }

    private static String traitsOf(CaptainsExample example) {
        return Words.listed(example.traits().stream().map(Scale::word).toList());
    }

    private static String countsOf(CaptainsExamples examples) {
        return Arrays.stream(Scale.values())
                .filter(trait -> examples.countOf(trait) > 0)
                .map(trait -> trait.word() + " " + examples.countOf(trait))
                .collect(Collectors.joining(", ")) + ".";
    }
}
