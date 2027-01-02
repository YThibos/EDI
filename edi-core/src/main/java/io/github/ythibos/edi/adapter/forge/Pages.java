package io.github.ythibos.edi.adapter.forge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.stream.StreamSupport;

import tools.jackson.databind.JsonNode;

final class Pages {

    private static final int ENTRIES_PER_PAGE = 100;

    private Pages() {
    }

    static List<JsonNode> everyEntry(IntFunction<JsonNode> pageNumbered) {
        List<JsonNode> entries = new ArrayList<>();
        JsonNode page;
        int number = 0;
        do {
            page = pageNumbered.apply(++number);
            StreamSupport.stream(page.spliterator(), false).forEach(entries::add);
        } while (page.size() == ENTRIES_PER_PAGE);
        return List.copyOf(entries);
    }

    static String numbered(String endpoint, int number) {
        return endpoint + (endpoint.contains("?") ? "&" : "?") + "per_page=" + ENTRIES_PER_PAGE + "&page=" + number;
    }
}
