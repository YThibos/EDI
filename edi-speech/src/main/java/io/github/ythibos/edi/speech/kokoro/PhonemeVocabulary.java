package io.github.ythibos.edi.speech.kokoro;

import java.util.HashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class PhonemeVocabulary {

    private final Map<Integer, Long> ids;

    private PhonemeVocabulary(Map<Integer, Long> ids) {
        this.ids = Map.copyOf(ids);
    }

    static PhonemeVocabulary fromConfiguration(String configuration) {
        Map<Integer, Long> ids = new HashMap<>();
        JsonNode vocabulary = JsonMapper.shared().readTree(configuration).path("vocab");
        vocabulary.properties().forEach(entry -> ids.put(entry.getKey().codePointAt(0), entry.getValue().asLong()));
        return new PhonemeVocabulary(ids);
    }

    String known(String phonemes) {
        StringBuilder known = new StringBuilder();
        phonemes.codePoints().filter(ids::containsKey).forEach(known::appendCodePoint);
        return known.toString();
    }

    long[] tokens(String phonemes) {
        return phonemes.codePoints().filter(ids::containsKey).mapToLong(ids::get).toArray();
    }
}
