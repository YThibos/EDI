package io.github.ythibos.edi.domain.tracker;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

import io.github.ythibos.edi.domain.project.WorkKey;

public sealed interface StoryLookup {

    String MARKDOWN = ".md";

    static StoryLookup of(WorkKey key, Collection<String> paths, Function<String, String> contentAt) {
        List<String> named = paths.stream().filter(path -> isNamedAfter(key, path)).sorted().toList();
        return switch (named.size()) {
            case 0 -> new Unusable("no story file in the story directory is named after " + key);
            case 1 -> lookedAt(key, named.getFirst(), contentAt.apply(named.getFirst()));
            default -> new Unusable("several story files are named after " + key + ": " + String.join(", ", named));
        };
    }

    private static StoryLookup lookedAt(WorkKey key, String path, String text) {
        Optional<WorkKey> inside = StoryKeyLine.keyIn(text);
        if (inside.isEmpty()) {
            return new Unusable(path + " carries no key line, so it is not known to be the story of " + key);
        }
        if (!inside.get().equals(key)) {
            return new Unusable(path + " is named after " + key + " but carries the key " + inside.get());
        }
        return new Found(path, text);
    }

    private static boolean isNamedAfter(WorkKey key, String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return name.toLowerCase(Locale.ROOT).endsWith(MARKDOWN) && WorkKey.opening(name).filter(key::equals).isPresent();
    }

    record Found(String path, String text) implements StoryLookup {
    }

    record Unusable(String because) implements StoryLookup {
    }
}
