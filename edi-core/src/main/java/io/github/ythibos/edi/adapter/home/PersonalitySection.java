package io.github.ythibos.edi.adapter.home;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.CaptainsPersonality;
import io.github.ythibos.edi.domain.personality.Level;
import io.github.ythibos.edi.domain.personality.PersonalityOverride;
import io.github.ythibos.edi.domain.personality.Preset;
import io.github.ythibos.edi.domain.personality.Scale;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

final class PersonalitySection {

    static final String NAME = "edi-personality";
    private static final String DEMO = "demo";
    private static final String EXAMPLES = "examples";

    private PersonalitySection() {
    }

    static CaptainsPersonality personalityIn(JsonNode section) {
        if (isAbsent(section) || !choosesAPersonality(requireAMapping(section))) {
            return CaptainsPersonality.UNCHOSEN;
        }
        return new CaptainsPersonality(Optional.of(Preset.BALANCED.personality().overriddenBy(levelsIn(section, NAME))), demoIn(section));
    }

    static CaptainsExamples examplesIn(JsonNode section) {
        if (isAbsent(section)) {
            return CaptainsExamples.NONE;
        }
        return onlyEntryNamed(requireAMapping(section), EXAMPLES).map(examples -> PersonalityExamples.in(examples, NAME + "." + EXAMPLES))
                .orElse(CaptainsExamples.NONE);
    }

    static Optional<ObjectNode> sectionOf(Content content, YAMLMapper writer) {
        if (content.holdsNothing()) {
            return Optional.empty();
        }
        ObjectNode section = writer.createObjectNode();
        if (content.personality().isChosen()) {
            content.personality().own().levels().forEach((scale, level) -> section.put(scale.word(), level.value()));
            ObjectNode demo = section.putObject(DEMO);
            content.personality().demo().levels().forEach((scale, level) -> demo.put(scale.word(), level.value()));
        }
        if (!content.examples().isEmpty()) {
            section.set(EXAMPLES, PersonalityExamples.listOf(content.examples(), writer));
        }
        return Optional.of(section);
    }

    private static boolean isAbsent(JsonNode section) {
        return section == null || section.isMissingNode() || section.isNull();
    }

    private static JsonNode requireAMapping(JsonNode section) {
        if (!section.isObject()) {
            throw new IllegalArgumentException(NAME + " holds the personality's scales and their levels, such as humour: 3.");
        }
        return section;
    }

    private static boolean choosesAPersonality(JsonNode section) {
        return section.properties().stream().anyMatch(entry -> !isNamed(entry.getKey(), EXAMPLES));
    }

    private static PersonalityOverride demoIn(JsonNode section) {
        Optional<JsonNode> demo = onlyEntryNamed(section, DEMO);
        if (demo.isEmpty() || demo.get().isNull()) {
            return PersonalityOverride.SHIPPED_DEMO;
        }
        if (!demo.get().isObject()) {
            throw new IllegalArgumentException(NAME + "." + DEMO + " holds the scales a demo overrides, such as formality: 4.");
        }
        return levelsIn(demo.get(), NAME + "." + DEMO);
    }

    private static Optional<JsonNode> onlyEntryNamed(JsonNode section, String word) {
        List<JsonNode> named = section.properties().stream().filter(entry -> isNamed(entry.getKey(), word)).map(Map.Entry::getValue).toList();
        if (named.size() > 1) {
            throw new IllegalArgumentException(NAME + " names " + word + " twice; name the " + word + " once.");
        }
        return named.stream().findFirst();
    }

    private static boolean isNamed(String key, String word) {
        return key.equalsIgnoreCase(word);
    }

    private static PersonalityOverride levelsIn(JsonNode levels, String path) {
        Map<Scale, Level> written = new EnumMap<>(Scale.class);
        levels.properties().stream()
                .filter(entry -> isAScale(entry.getKey()))
                .forEach(entry -> writeOnce(written, Scale.named(entry.getKey()), levelOf(entry.getValue(), path + "." + entry.getKey()), path));
        return new PersonalityOverride(written);
    }

    private static boolean isAScale(String key) {
        return !isNamed(key, DEMO) && !isNamed(key, EXAMPLES);
    }

    private static void writeOnce(Map<Scale, Level> written, Scale scale, Level level, String path) {
        if (written.put(scale, level) != null) {
            throw new IllegalArgumentException(path + " names " + scale.word() + " twice; name each scale once.");
        }
    }

    private static Level levelOf(JsonNode written, String path) {
        if (!written.isIntegralNumber() || !Level.admits(written.asInt())) {
            throw new IllegalArgumentException(path + " holds " + written
                    + ", which is not a level from 1 to 5; write a level from 1 to 5 there,"
                    + " or remove the levels from the edi-personality section, keeping its examples, to start from Balanced.");
        }
        return Level.of(written.asInt());
    }

    record Content(CaptainsPersonality personality, CaptainsExamples examples) {

        boolean holdsNothing() {
            return !personality.isChosen() && examples.isEmpty();
        }
    }
}
