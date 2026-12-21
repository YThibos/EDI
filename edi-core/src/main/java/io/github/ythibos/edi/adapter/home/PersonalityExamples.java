package io.github.ythibos.edi.adapter.home;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.personality.CaptainsExample;
import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.personality.Scale;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

final class PersonalityExamples {

    private static final String SAID = "said";
    private static final String FIT = "fit";
    private static final String TRAITS = "traits";
    private static final String MOOD = "mood";
    private static final String ADDED = "added";

    private PersonalityExamples() {
    }

    static CaptainsExamples in(JsonNode examples, String path) {
        if (examples.isNull()) {
            return CaptainsExamples.NONE;
        }
        if (!examples.isArray()) {
            throw new IllegalArgumentException(path + " holds a list of the captain's exchanges, each with said, fit, traits, mood and added.");
        }
        return new CaptainsExamples(IntStream.range(0, examples.size()).mapToObj(index -> exampleIn(examples.get(index), path, index + 1)).toList());
    }

    static ArrayNode listOf(CaptainsExamples examples, YAMLMapper writer) {
        ArrayNode list = writer.createArrayNode();
        examples.inOrderKept().forEach(example -> write(example, list.addObject()));
        return list;
    }

    private static CaptainsExample exampleIn(JsonNode entry, String path, int number) {
        String example = path + ", example " + number + ",";
        if (!entry.isObject()) {
            throw new IllegalArgumentException(example + " is no exchange; write it with said, fit, traits, mood and added.");
        }
        try {
            return new CaptainsExample(textIn(entry, SAID), textIn(entry, FIT), traitsIn(entry.path(TRAITS)), moodIn(entry.path(MOOD)), addedIn(entry));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException(example + " is refused: " + invalid.getMessage());
        }
    }

    private static String textIn(JsonNode entry, String field) {
        JsonNode text = entry.path(field);
        return text.isString() ? text.asString() : null;
    }

    private static Set<Scale> traitsIn(JsonNode traits) {
        if (!traits.isArray() || traits.isEmpty()) {
            throw new IllegalArgumentException(TRAITS + " holds the traits the exchange shows, such as [humour, warmth].");
        }
        Set<Scale> named = EnumSet.noneOf(Scale.class);
        traits.forEach(trait -> named.add(Scale.named(trait.asString())));
        return named;
    }

    private static Optional<Mood> moodIn(JsonNode mood) {
        return mood.isMissingNode() || mood.isNull() ? Optional.empty() : Optional.of(Mood.named(mood.asString()));
    }

    private static LocalDate addedIn(JsonNode entry) {
        String added = textIn(entry, ADDED);
        if (added == null) {
            throw new IllegalArgumentException(ADDED + " holds the day the exchange was kept, such as 2026-12-16.");
        }
        try {
            return LocalDate.parse(added.strip());
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException(ADDED + " holds " + added + ", which is not a day such as 2026-12-16.");
        }
    }

    private static void write(CaptainsExample example, ObjectNode entry) {
        entry.put(SAID, example.said());
        entry.put(FIT, example.fit());
        ArrayNode traits = entry.putArray(TRAITS);
        example.traits().forEach(trait -> traits.add(trait.word()));
        example.mood().ifPresent(mood -> entry.put(MOOD, mood.word()));
        entry.put(ADDED, example.added().toString());
    }
}
