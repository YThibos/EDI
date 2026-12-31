package io.github.ythibos.edi.web.update;

import java.util.ArrayList;
import java.util.List;

import io.github.ythibos.edi.domain.update.UpdateWorth;

public final class UpdateWords {

    private UpdateWords() {
    }

    public static String headline(UpdateWorth update) {
        return "An update is worth it: " + update.count() + (update.count() == 1 ? " change waits" : " changes wait");
    }

    public static List<String> lines(UpdateWorth update) {
        if (!update.isWorthIt()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>(List.of(headline(update)));
        update.titles().forEach(title -> lines.add("  " + title));
        return lines;
    }
}
