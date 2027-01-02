package io.github.ythibos.edi.domain.speech;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.primary.TurnKind;

public record SpokenKinds(Set<TurnKind> chosen) {

    public static final SpokenKinds TYPED_ALONE = new SpokenKinds(EnumSet.of(TurnKind.TYPED));
    public static final SpokenKinds EVERY_KIND = new SpokenKinds(EnumSet.allOf(TurnKind.class));
    public static final SpokenKinds UNNAMED = TYPED_ALONE;

    private static final String TYPED_TURNS = "typed-turns";
    private static final String EVERY_TURN = "every-turn";

    public SpokenKinds {
        if (chosen.isEmpty()) {
            throw new IllegalArgumentException("speech.speaks names no kind of reply; name one or more of " + everyWord()
                    + ", or switch speech off with edi speech off.");
        }
        chosen = Collections.unmodifiableSet(EnumSet.copyOf(chosen));
    }

    public static SpokenKinds named(List<String> names) {
        return new SpokenKinds(names.stream().map(SpokenKinds::kindsNamed).flatMap(Collection::stream).collect(Collectors.toSet()));
    }

    public boolean include(TurnKind kind) {
        return chosen.contains(kind);
    }

    public List<TurnKind> readAloud() {
        return Arrays.stream(TurnKind.values()).filter(this::include).toList();
    }

    public List<TurnKind> notReadAloud() {
        return Arrays.stream(TurnKind.values()).filter(kind -> !include(kind)).toList();
    }

    private static Set<TurnKind> kindsNamed(String name) {
        String word = String.valueOf(name).strip();
        return switch (word) {
            case TYPED_TURNS -> TYPED_ALONE.chosen();
            case EVERY_TURN -> EVERY_KIND.chosen();
            default -> Set.of(kindNamed(word));
        };
    }

    private static TurnKind kindNamed(String word) {
        return TurnKind.called(word).orElseThrow(() -> new IllegalArgumentException(
                "speech.speaks holds \"" + word + "\", which is no kind of reply; the kinds are " + everyWord() + "."));
    }

    private static String everyWord() {
        return Arrays.stream(TurnKind.values()).map(TurnKind::word).collect(Collectors.joining(", "));
    }
}
