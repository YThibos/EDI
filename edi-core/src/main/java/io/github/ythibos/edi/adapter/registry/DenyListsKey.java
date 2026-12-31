package io.github.ythibos.edi.adapter.registry;

import java.util.Locale;

import tools.jackson.databind.JsonNode;

final class DenyListsKey {

    private static final String KEY = "denyLists";
    private static final String LETTERS_WITHOUT_THE_FINAL_S = "denylist";

    private DenyListsKey() {
    }

    static void requireSpeltRightIn(JsonNode project) {
        project.propertyNames().stream().filter(DenyListsKey::isANearMiss).findFirst().ifPresent(key -> {
            throw new IllegalArgumentException(project.path("name").asString() + " names " + key + ", which is no key of a registry entry; write " + KEY
                    + " instead, so its pushes are checked against those lists.");
        });
    }

    private static boolean isANearMiss(String key) {
        String letters = key.toLowerCase(Locale.ROOT).replaceAll("[-_]", "");
        return !key.equals(KEY) && (letters.equals(LETTERS_WITHOUT_THE_FINAL_S) || letters.equals(LETTERS_WITHOUT_THE_FINAL_S + "s"));
    }
}
